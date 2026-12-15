package com.daelim.supportfit.consultation;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class CandidateFeedbackTests {
    @Test void feedbackUsesOnlyTheGuidedReplyAndRetainsTheRevision() {
        var message = ConsultationMessage.reply(org.mockito.Mockito.mock(ConsultationSession.class), "질문", Instant.now());
        assertThat(ChatController.Entry.from(message).feedback()).isNull();
        var answers = Map.of("HOUSING", "미확인");
        message.remember(new GuidedState("주택", "https://www.ansan.go.kr/", "v1", answers, "RESIDENCE"));
        var entry = ChatController.Entry.from(message);
        assertThat(entry.feedback().answers()).isEqualTo(answers);
        assertThat(entry.feedback().revision()).isEqualTo("v1");
        assertThat(entry.feedback().pending()).isTrue();
    }
}
