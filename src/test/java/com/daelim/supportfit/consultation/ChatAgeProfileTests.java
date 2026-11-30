package com.daelim.supportfit.consultation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = "supportfit.privacy-version=test")
class ChatAgeProfileTests {
    @Autowired ConsultationSessionService sessions;
    @Autowired ChatTurnService turns;
    @Autowired ChatAgeProfile profile;

    @Test
    void userReviewsSuggestionAndLaterMessagesPreserveDecision() {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        var token = session.sessionToken();
        turns.send(id, token, "25살입니다.");
        assertThat(profile.get(id, token)).isEqualTo(new ChatAgeProfile.View(2, 25, "PROPOSED"));
        profile.review(id, token, new ChatAgeProfile.Review(2, 26));
        turns.send(id, token, "친구는 27살이에요.");
        assertThat(profile.get(id, token)).isEqualTo(new ChatAgeProfile.View(3, 26, "CONFIRMED"));
        assertThatThrownBy(() -> profile.review(id, token, new ChatAgeProfile.Review(2, 27)))
                .isInstanceOf(ResponseStatusException.class);
        profile.review(id, token, new ChatAgeProfile.Review(3, null));
        turns.send(id, token, "저는 25살이에요.");
        assertThat(profile.get(id, token)).isEqualTo(new ChatAgeProfile.View(4, null, "SKIPPED"));
        sessions.delete(id, token);
    }
}
