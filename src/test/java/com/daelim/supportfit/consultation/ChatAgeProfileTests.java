package com.daelim.supportfit.consultation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = "supportfit.privacy-version=test")
class ChatAgeProfileTests {
    @Test
    void proposesPersonalBirthYearAndKeepsConfirmedCorrection() {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        var token = session.sessionToken();
        turns.send(id, token, "친구는 1999년생이에요.");
        assertThat(profile.get(id, token).birthYear()).isNull();
        turns.send(id, token, "저는 2001년생이에요.");
        var proposal = profile.get(id, token);
        assertThat(proposal.state()).isEqualTo("PROPOSED");
        assertThat(proposal.birthYear()).isEqualTo(2001);
        profile.review(id, token, new ChatAgeProfile.Review(proposal.profileVersion(), null, null, null, 2002));
        turns.send(id, token, "저는 2003년생이에요.");
        assertThat(profile.get(id, token).birthYear()).isEqualTo(2002);
    }

    @Test
    void concurrentAgeChangesAtOneVersionCommitExactlyOnce() throws Exception {
        var session = sessions.create(true, "test");
        var workers = java.util.concurrent.Executors.newFixedThreadPool(2);
        var ready = new java.util.concurrent.CyclicBarrier(2);
        try {
            java.util.concurrent.Callable<Integer> save = () -> {
                ready.await(5, java.util.concurrent.TimeUnit.SECONDS);
                try {
                    profile.review(session.sessionId(), session.sessionToken(), new ChatAgeProfile.Review(1, 25, null, null));
                    return 200;
                } catch (ResponseStatusException conflict) {
                    return conflict.getStatusCode().value();
                }
            };
            var first = workers.submit(save);
            var second = workers.submit(save);
            assertThat(java.util.List.of(first.get(10, java.util.concurrent.TimeUnit.SECONDS),
                    second.get(10, java.util.concurrent.TimeUnit.SECONDS))).containsExactlyInAnyOrder(200,409);
            assertThat(profile.get(session.sessionId(), session.sessionToken()).profileVersion()).isEqualTo(2);
        } finally {
            workers.shutdownNow();
            sessions.delete(session.sessionId(), session.sessionToken());
        }
    }
    @Test
    void directlyProvidedAgeCanBeSkippedAndEnteredAgain() {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        var token = session.sessionToken();
        var date = java.time.LocalDate.of(2026, 12, 1);
        var first = profile.review(id, token, new ChatAgeProfile.Review(1, 24, ChatAgeProfile.Basis.INTERNATIONAL, date));
        assertThat(first).isEqualTo(new ChatAgeProfile.View(2, 24, "CONFIRMED", ChatAgeProfile.Basis.INTERNATIONAL, date));
        var skipped = profile.review(id, token, new ChatAgeProfile.Review(2, null, null, null));
        assertThat(skipped.state()).isEqualTo("SKIPPED");
        assertThat(skipped.ageAsOf()).isNull();
        assertThat(profile.review(id, token, new ChatAgeProfile.Review(3, 25, ChatAgeProfile.Basis.INTERNATIONAL, date)).years()).isEqualTo(25);
        sessions.delete(id, token);
    }

    @Test
    void confirmsAgeWithExplicitDateAndClearsDateWhenBasisIsUnknown() {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        var token = session.sessionToken();
        var date = java.time.LocalDate.of(2026, 11, 25);
        turns.send(id, token, "25살입니다.");
        assertThatThrownBy(() -> profile.review(id, token,
                new ChatAgeProfile.Review(2, 25, ChatAgeProfile.Basis.INTERNATIONAL, null)))
                .isInstanceOf(ResponseStatusException.class);
        profile.review(id, token, new ChatAgeProfile.Review(2, 25, ChatAgeProfile.Basis.INTERNATIONAL, date));
        assertThat(profile.get(id, token)).isEqualTo(new ChatAgeProfile.View(3, 25, "CONFIRMED",
                ChatAgeProfile.Basis.INTERNATIONAL, date));
        profile.review(id, token, new ChatAgeProfile.Review(3, 25, ChatAgeProfile.Basis.UNKNOWN, null));
        assertThat(profile.get(id, token)).isEqualTo(new ChatAgeProfile.View(4, 25, "CONFIRMED",
                ChatAgeProfile.Basis.UNKNOWN, null));
    }
    @Autowired ConsultationSessionService sessions;
    @Autowired ChatTurnService turns;
    @Autowired ChatAgeProfile profile;

    @Test
    void userReviewsSuggestionAndLaterMessagesPreserveDecision() {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        var token = session.sessionToken();
        turns.send(id, token, "25살입니다.");
        assertThat(profile.get(id, token)).isEqualTo(new ChatAgeProfile.View(2, 25, "PROPOSED", null, null));
        profile.review(id, token, new ChatAgeProfile.Review(2, 26, null, null));
        turns.send(id, token, "친구는 27살이에요.");
        assertThat(profile.get(id, token)).isEqualTo(new ChatAgeProfile.View(3, 26, "CONFIRMED", null, null));
        assertThatThrownBy(() -> profile.review(id, token, new ChatAgeProfile.Review(2, 27, null, null)))
                .isInstanceOf(ResponseStatusException.class);
        profile.review(id, token, new ChatAgeProfile.Review(3, null, null, null));
        turns.send(id, token, "저는 25살이에요.");
        assertThat(profile.get(id, token)).isEqualTo(new ChatAgeProfile.View(4, null, "SKIPPED", null, null));
        sessions.delete(id, token);
    }
}
