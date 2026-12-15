package com.daelim.supportfit.consultation;

import com.daelim.supportfit.program.OfficialNoticeCatalog;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
class OfficialMatches {
    record Candidate(OfficialNoticeCatalog.Notice notice, String assessment, List<String> reasons, boolean guided, InterviewGuidance.Review interview, boolean askHousing, java.util.Map<String,Integer> evidenceOrdinals) {}
    record Matches(String state, List<Candidate> candidates) {}
    private final EligibilityTree rules;
    private final InterviewGuidance interviews;
    private final OfficialNoticeCatalog catalog;
    private final ChatAgeProfile profiles;
    private final RentAnswerRepository answers;
    OfficialMatches(OfficialNoticeCatalog catalog, ChatAgeProfile profiles, RentAnswerRepository answers, InterviewGuidance interviews, EligibilityTree rules, ReviewSnapshots snapshots, ConsultationSessionService sessions) {
        this.snapshots = snapshots;
        this.sessions = sessions;
        this.rules = rules;
        this.interviews = interviews;
        this.catalog = catalog;
        this.profiles = profiles;
        this.answers = answers;
    }

    private final ReviewSnapshots snapshots;
    private final ConsultationSessionService sessions;

    @PostMapping(value="/chat/{id}/official-matches", consumes="application/json")
    @Transactional
    ResponseEntity<Matches> evaluate(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        sessions.requireOwnedSession(id, token);
        snapshots.lockSession(id);
        var profile = profiles.summary(id, token);
        var result = match(id, profile);
        snapshots.recordMatches(id, profile.age().profileVersion(), result.getBody().candidates());
        return result;
    }

    @GetMapping("/chat/{id}/official-matches")
    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    ResponseEntity<Matches> get(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        var profile = profiles.summary(id, token);

        return match(id, profile);
    }

    private ResponseEntity<Matches> match(UUID id, ChatAgeProfile.Summary profile) {
        var saved = answers.load(id);
        boolean outsideAnsan = profile.region() != null && "CONFIRMED".equals(profile.region().state())
                && profile.region().region() == RegionProfile.Region.OTHER;
        var notices = catalog.notices(outsideAnsan);
        var candidates = notices.stream()

                .filter(n -> profile.interests().isEmpty()
                || profile.interests().stream().anyMatch(i -> i.name().equals(n.category())))
                .map(n -> {
                    if (SampleChecklist.INTERVIEW_VERSION.equals(n.versionId())) {
                        var interview = interviews.read(id, profile.age());
                        return new Candidate(n, interview.status(), interview.reasons(), false, interview, false, interview.evidenceOrdinals());
                    }
                    if (!RentAnswerRepository.NOTICE_VERSION.equals(n.versionId())) {
                        var assessment = rules.evaluate(n.versionId(), profile);
                        return new Candidate(n, assessment.status(), assessment.reasons(), false, null, assessment.askHousing(), assessment.evidenceOrdinals());
                    }
                    var result = RentNoticeReview.evaluate(profile.age(), saved.answers());
                    return new Candidate(n, result.status(), result.reasons(), true, null, false,
                            result.reasons().stream().collect(java.util.stream.Collectors.toMap(reason -> reason, reason -> 1)));
                }).sorted(java.util.Comparator.comparing((Candidate item) -> "조건 불일치".equals(item.assessment()))
                        .thenComparing(item -> item.notice().recruitmentStatus() == OfficialNoticeCatalog.RecruitmentStatus.CLOSED))
                .toList();
        boolean noReviewedData = notices.isEmpty() && (!outsideAnsan || catalog.notices().isEmpty());
        if (noReviewedData && catalog.allEnabledSourcesFailed()) throw new DataUnavailableException();
        String state = noReviewedData ? "NO_DATA" : candidates.isEmpty() ? "NO_MATCH" : "RESULTS";
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Matches(state, candidates));
    }
}
