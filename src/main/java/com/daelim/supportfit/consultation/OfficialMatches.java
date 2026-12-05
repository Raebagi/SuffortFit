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
    record Candidate(OfficialNoticeCatalog.Notice notice, String assessment, List<String> reasons, boolean guided, InterviewGuidance.Review interview) {}
    record Matches(String state, List<Candidate> candidates) {}
    private final InterviewGuidance interviews;
    private final OfficialNoticeCatalog catalog;
    private final ChatAgeProfile profiles;
    private final RentAnswerRepository answers;
    OfficialMatches(OfficialNoticeCatalog catalog, ChatAgeProfile profiles, RentAnswerRepository answers, InterviewGuidance interviews) {
        this.interviews = interviews;
        this.catalog = catalog;
        this.profiles = profiles;
        this.answers = answers;
    }

    @GetMapping("/chat/{id}/official-matches")
    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    ResponseEntity<Matches> get(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        var profile = profiles.summary(id, token);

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
                        return new Candidate(n, interview.status(), interview.reasons(), false, interview);
                    }
                    if (!RentAnswerRepository.NOTICE_VERSION.equals(n.versionId()))
                        return new Candidate(n, "추가 확인 필요", List.of("원문에서 지원 조건을 확인하세요."), false, null);
                    var result = RentNoticeReview.evaluate(profile.age(), saved.answers());
                    return new Candidate(n, result.status(), result.reasons(), true, null);
                }).toList();
        String state = notices.isEmpty() && (!outsideAnsan || catalog.notices().isEmpty()) ? "NO_DATA" : candidates.isEmpty() ? "NO_MATCH" : "RESULTS";
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Matches(state, candidates));
    }
}
