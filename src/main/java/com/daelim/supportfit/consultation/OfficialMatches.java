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
    record Candidate(OfficialNoticeCatalog.Notice notice, String assessment, List<String> reasons, boolean guided) {}
    record Matches(String state, List<Candidate> candidates) {}
    private final OfficialNoticeCatalog catalog;
    private final ChatAgeProfile profiles;
    private final RentAnswerRepository answers;
    OfficialMatches(OfficialNoticeCatalog catalog, ChatAgeProfile profiles, RentAnswerRepository answers) {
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
                    if (!RentAnswerRepository.NOTICE_VERSION.equals(n.versionId()))
                        return new Candidate(n, "추가 확인 필요", "EMPLOYMENT".equals(n.category()) && n.versionId().equals(SampleChecklist.INTERVIEW_VERSION)
                                ? List.of("안산시 주민등록, 18~39세, 면접 일정과 남은 대여 횟수를 확인하세요.") : List.of("원문에서 지원 조건을 확인하세요."), false);
                    var result = RentNoticeReview.evaluate(profile.age(), saved.answers());
                    return new Candidate(n, result.status(), result.reasons(), true);
                }).toList();
        String state = notices.isEmpty() && (!outsideAnsan || catalog.notices().isEmpty()) ? "NO_DATA" : candidates.isEmpty() ? "NO_MATCH" : "RESULTS";
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new Matches(state, candidates));
    }
}
