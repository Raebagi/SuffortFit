package com.daelim.supportfit.consultation;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "SUPPORTFIT_TEST_LOCAL_MODEL", matches = ".+")
class LocalModelAcceptanceTests {
    @Test
    void selectsFollowUpQuestionsForHousingAndJobSearch() {
        var model = System.getenv("SUPPORTFIT_TEST_LOCAL_MODEL");
        var assistant = new LocalFollowUp(new OllamaIntent(JsonMapper.builder().build(), model));
        assertThat(assistant.next(List.of(), "매달 집주인에게 내는 방값이 부담돼요.", false, false))
                .isEqualTo(LocalFollowUp.RENT);
        assertThat(assistant.next(List.of(), "일자리를 구하는 중인데 면접 준비 비용이 필요해요.", false, false))
                .contains("취업을 관심 분야로");
    }
}
