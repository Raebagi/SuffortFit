package com.daelim.supportfit.consultation;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties="supportfit.privacy-version=test-v1")
@Transactional
class CandidateRequestTests {
    @Autowired ConsultationSessionService sessions;
    @Autowired ChatTurnService chat;
    @Autowired RegionProfile regions;

    @Test void keepsKeywordSearchSeparateAndRequiresConfirmedInformation() {
        assertThat(CandidateRequest.matches("청년 공고 찾아줘")).isFalse();
        assertThat(CandidateRequest.matches("경기도 지원제도 알려줘")).isTrue();
        assertThat(CandidateRequest.matches("중앙정부 지원 추천해줘")).isTrue();
        assertThat(CandidateRequest.matches("내 상황에 맞는 지원 제도 추천해 줘")).isTrue();
        var session = sessions.create(true, "test-v1");
        var id = session.sessionId();
        var token = session.sessionToken();
        var request = "나한테 맞는 공고 보여줘";
        assertThat(ChatController.Entry.from(chat.send(id, token, request).reply()).showCandidates()).isFalse();
        regions.update(id, token, 1, RegionProfile.Region.ANSAN);
        var turn = chat.send(id, token, request);
        assertThat(ChatController.Entry.from(turn.reply()).showCandidates()).isTrue();
        assertThat(ChatController.Entry.from(turn.user()).showCandidates()).isFalse();
    }
}
