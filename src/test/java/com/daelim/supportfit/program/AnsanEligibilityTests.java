package com.daelim.supportfit.program;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;
import static com.daelim.supportfit.program.AnsanEligibility.Field.*;

class AnsanEligibilityTests {
    @Test void distinguishesChildMonthsFromAgeAndKeepsIncomeBoundary() {
        var conditions = AnsanEligibility.extract("지원대상 : 관내 24개월 ~ 47개월 아동 (기준중위소득 150%이하 가구)");
        assertThat(conditions).extracting(AnsanEligibility.Condition::field).containsExactly(CHILD_MONTHS, MEDIAN_INCOME);
        assertThat(conditions.get(1).expression()).isEqualTo("기준중위소득 150%이하");
    }

    @Test void retainsAlternativeRulesAndRelevantEvidence() {
        var conditions = AnsanEligibility.extract("""
                공익활동 : 65세 이상 (일부 60세 이상)
                공고일 기준 만 18세 이상 ~ 만 40세 미만
                공고일(2026.11.11.)기준 안산시에 주민등록이 되어있는 19~39세 청년 또는 대학생 ○ 문의 031-123-4567
                무주택세대구성원 중 미취업자
                """);
        assertThat(conditions).extracting(AnsanEligibility.Condition::expression)
                .containsExactly("65세 이상", "60세 이상", "만 18세 이상 ~ 만 40세 미만",
                        "19~39세", "안산시에 주민등록", "무주택세대구성원", "미취업자");
        assertThat(conditions.get(3).evidence()).contains("또는 대학생");
    }

    @Test void skipsContactLinesHouseholdCountsAndDurations() {
        assertThat(AnsanEligibility.extract("""
                청년 110세대, 거주기간 24개월 ~ 47개월
                19세 이상 문의 031-123-4567
                월 90만원, 지원 비율 50% 이상
                """)).isEmpty();
    }
}
