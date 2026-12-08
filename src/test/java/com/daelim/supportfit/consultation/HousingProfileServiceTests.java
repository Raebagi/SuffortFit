package com.daelim.supportfit.consultation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties="supportfit.privacy-version=test")
class HousingProfileServiceTests {
    @Autowired RegionProfile regions;
    @Autowired ChatAgeProfile onboardingAge;
    @Autowired ConsultationSessionService sessions;
    @Autowired ChatTurnService turns;
    @Autowired ChatAgeProfile profiles;
    @Autowired HousingProfileService housing;
    @Autowired SampleChecklist checklist;
    @Autowired ChatMessages messages;

    @Test
    void cardAnswerSupersedesPendingChatQuestionAndIsNotAskedAgain() {
        var owner = sessions.create(true, "test");
        var id = owner.sessionId();
        regions.update(id, owner.sessionToken(), owner.profileVersion(), RegionProfile.Region.ANSAN);
        onboardingAge.review(id, owner.sessionToken(), new ChatAgeProfile.Review(owner.profileVersion() + 1, null, null, null));
        var token = owner.sessionToken();
        var prompt = turns.send(id, token, "월세 지원").reply();
        housing.revise(id, token, profiles.get(id, token).profileVersion(), HousingAnswer.SKIPPED);
        assertThatThrownBy(() -> turns.send(id, token, "월세", prompt.getId()))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(turns.send(id, token, "월세 지원").reply().getContent()).isNotEqualTo(LocalFollowUp.RENT);
        assertThat(profiles.summary(id, token).housing().state()).isEqualTo("SKIPPED");
        sessions.delete(id,token);
    }

    @Test
    void revisesRecommendationWithoutRewritingHistoryOrPreparation() {
        var owner = sessions.create(true, "test");
        var id = owner.sessionId();
        regions.update(id, owner.sessionToken(), owner.profileVersion(), RegionProfile.Region.ANSAN);
        onboardingAge.review(id, owner.sessionToken(), new ChatAgeProfile.Review(owner.profileVersion() + 1, null, null, null));
        var token = owner.sessionToken();
        var prompt = turns.send(id, token, "자취해요").reply();
        var original = turns.send(id, token, "전세", prompt.getId()).user();
        var progress = checklist.set(id, token, SampleChecklist.Item.REVIEW, true, 1);
        var before = profiles.summary(id, token);
        int version = before.age().profileVersion();
        assertThat(before.getSampleRecommendation().status()).isEqualTo("조건 불일치");
        housing.revise(id, token, version, HousingAnswer.MONTHLY_RENT);
        var after = profiles.summary(id, token);
        assertThat(after.expiresAt()).isEqualTo(before.expiresAt());
        assertThat(after.expiresAt().getEpochSecond()).isEqualTo(owner.expiresAt().getEpochSecond());
        assertThat(after.housing().value()).isEqualTo("MONTHLY_RENT");
        assertThat(after.getSampleRecommendation().status()).isEqualTo("추가 확인 필요");
        assertThatThrownBy(() -> housing.revise(id, token, version, HousingAnswer.OWNED))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(messages.findById(original.getId()).orElseThrow().getContent()).isEqualTo("전세");
        assertThat(checklist.get(id, token)).isEqualTo(progress);
        housing.revise(id, token, after.age().profileVersion(), HousingAnswer.UNKNOWN);
        assertThat(profiles.summary(id, token).housing()).isEqualTo(new ChatAgeProfile.Housing("UNKNOWN", null));
        sessions.delete(id, token);
    }
}
