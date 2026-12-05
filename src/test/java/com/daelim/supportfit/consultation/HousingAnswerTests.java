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
    @Autowired ChatTurnService turns;
    @Autowired ConsultationSessionService sessions;
    @Autowired JdbcTemplate jdbc;

    @ParameterizedTest
    @CsvSource({"월세,CONFIRMED,MONTHLY_RENT","전세,CONFIRMED,JEONSE","잘 모르겠어요,UNKNOWN,","건너뛰기,SKIPPED,"})
    void savesOnlyExplicitAnswer(String label, String state, String expected) {
        var session = sessions.create(true, "test");
        var id = session.sessionId();
        var token = session.sessionToken();
        var question = turns.send(id, token, "자취해요").reply();
        assertThat(HousingAnswer.choices(question)).contains(label);
        assertThat(jdbc.queryForObject("select count(*) from profile_fact where session_id=?", Integer.class, id)).isZero();
        turns.send(id, token, label, question.getId());
        var fact = jdbc.queryForMap("select state, cast(value_json as varchar) as val from profile_fact where session_id=? and field_key='housingType'", id);
        assertThat(fact.get("state")).isEqualTo(state);
        assertThat(fact.get("val")).isEqualTo(expected == null ? null : "\"" + expected + "\"");
        assertThatThrownBy(() -> turns.send(id, token, label, question.getId())).isInstanceOf(ResponseStatusException.class);
        sessions.delete(id, token);
    }
}
