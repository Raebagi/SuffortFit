package com.daelim.supportfit.consultation;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = "supportfit.privacy-version=test")
class HousingAnswerTests {
    @Autowired RegionProfile regions;
    @Autowired ChatAgeProfile onboardingAge;
    @Autowired ChatTurnService turns;
    @Autowired ConsultationSessionService sessions;
    @Autowired JdbcTemplate jdbc;

    @ParameterizedTest
    @CsvSource({"월세로 살아요.,MONTHLY_RENT", "전세예요,JEONSE", "월세로 이사할까 고민해요,", "친구는 월세예요,"})
    void typedReplyToHousingPromptSavesOnlyExplicitAnswers(String text, String expected) {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        regions.update(id, session.sessionToken(), session.profileVersion(), RegionProfile.Region.ANSAN);
        onboardingAge.review(id, session.sessionToken(), new ChatAgeProfile.Review(session.profileVersion() + 1, null, null, null));
        turns.send(id, session.sessionToken(), "자취해요");
        var turn = turns.send(id, session.sessionToken(), text);
        var values = jdbc.queryForList("select cast(value_json as varchar) from profile_fact where session_id=? and field_key='housingType'", String.class, id);
        if (expected == null) assertThat(values).isEmpty();
        else {
            assertThat(values).containsExactly("\"" + expected + "\"");
            assertThat(turn.reply().getContent()).contains("맞춤 공고");
        }
        sessions.delete(id, session.sessionToken());
    }

    @ParameterizedTest
    @CsvSource({"월세,CONFIRMED,MONTHLY_RENT","전세,CONFIRMED,JEONSE","잘 모르겠어요,UNKNOWN,","건너뛰기,SKIPPED,"})
    void savesOnlyExplicitAnswer(String label, String state, String expected) {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        regions.update(id, session.sessionToken(), session.profileVersion(), RegionProfile.Region.ANSAN);
        onboardingAge.review(id, session.sessionToken(), new ChatAgeProfile.Review(session.profileVersion() + 1, null, null, null));
        var token = session.sessionToken();
        var question = turns.send(id, token, "자취해요").reply();
        assertThat(HousingAnswer.choices(question)).contains(label);
        assertThat(jdbc.queryForObject("select count(*) from profile_fact where session_id=? and field_key='housingType'", Integer.class, id)).isZero();
        turns.send(id, token, label, question.getId());
        var fact = jdbc.queryForMap("select state, cast(value_json as varchar) as val from profile_fact where session_id=? and field_key='housingType'", id);
        assertThat(fact.get("state")).isEqualTo(state);
        assertThat(fact.get("val")).isEqualTo(expected == null ? null : "\"" + expected + "\"");
        assertThatThrownBy(() -> turns.send(id, token, label, question.getId())).isInstanceOf(ResponseStatusException.class);
        sessions.delete(id, token);
    }
}
