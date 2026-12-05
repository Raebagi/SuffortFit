package com.daelim.supportfit.consultation;

import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import static org.assertj.core.api.Assertions.assertThat;

class SampleRecommendationTests {
    @org.junit.jupiter.api.Test
    void filtersByInterestWithoutChangingEligibility() {
        var age = new ChatAgeProfile.View(1, 25, "CONFIRMED", ChatAgeProfile.Basis.INTERNATIONAL,
                SampleRecommendation.AGE_DATE);
        var housing = new ChatAgeProfile.Housing("CONFIRMED", "JEONSE");
        var unfiltered = new ChatAgeProfile.Summary(age, housing, java.util.List.of(), null, null);
        var mixed = new ChatAgeProfile.Summary(age, housing,
                java.util.List.of(InterestProfile.Field.EMPLOYMENT, InterestProfile.Field.HOUSING), null, null);
        var employment = new ChatAgeProfile.Summary(age, housing, java.util.List.of(InterestProfile.Field.EMPLOYMENT), null, null);
        assertThat(unfiltered.getMatchingSamples()).extracting(SampleRecommendation::programKey)
                .containsExactly("rent", "career-workshop");
        assertThat(mixed.getMatchingSamples()).isEqualTo(unfiltered.getMatchingSamples());
        assertThat(mixed.getMatchingSamples().get(0).status()).isEqualTo("조건 불일치");
        assertThat(employment.getMatchingSamples()).singleElement().satisfies(sample -> {
            assertThat(sample.category()).isEqualTo(InterestProfile.Field.EMPLOYMENT);
            assertThat(sample.status()).isEqualTo("조건 충족 가능");
            assertThat(sample.reasons()).hasSize(1);
        });
        assertThat(new ChatAgeProfile.Summary(age, housing, java.util.List.of(InterestProfile.Field.EDUCATION), null, null)
                .getMatchingSamples()).isEmpty();
    }
    @ParameterizedTest
    @CsvSource({
        "19,CONFIRMED,2026-12-01,MONTHLY_RENT,조건 충족 가능",
        "34,CONFIRMED,2026-12-01,MONTHLY_RENT,조건 충족 가능",
        "35,CONFIRMED,2026-12-01,,조건 불일치",
        "18,CONFIRMED,2026-12-01,MONTHLY_RENT,조건 불일치",
        "25,PROPOSED,,JEONSE,조건 불일치",
        "25,PROPOSED,,MONTHLY_RENT,추가 확인 필요",
        "25,CONFIRMED,2026-11-30,MONTHLY_RENT,추가 확인 필요",
        "25,CONFIRMED,2026-12-01,,추가 확인 필요"
    })
    void evaluatesBothRequiredConditions(int years, String state, LocalDate date, String type, String expected) {
        var age = new ChatAgeProfile.View(1, years, state, ChatAgeProfile.Basis.INTERNATIONAL, date);
        var housing = type == null ? null : new ChatAgeProfile.Housing("CONFIRMED", type);
        var result = SampleRecommendation.evaluate(new ChatAgeProfile.Summary(age, housing, java.util.List.of(), null, null));
        assertThat(result.status()).isEqualTo(expected);
        assertThat(result.reasons()).hasSize(2);
    }
}
