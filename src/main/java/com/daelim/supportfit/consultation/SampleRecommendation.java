package com.daelim.supportfit.consultation;

import java.time.LocalDate;
import java.util.List;

/** Local exercise: both conditions must hold on the sample notice. */
record SampleRecommendation(String programKey, InterestProfile.Field category, String title, String status, List<String> reasons) {
    static final LocalDate AGE_DATE = LocalDate.of(2026, 12, 1);

    private enum Match { PASS, UNKNOWN, FAIL }
    private record Check(Match match, String reason) {}

    static SampleRecommendation evaluate(ChatAgeProfile.Summary profile) {
        return result("rent", InterestProfile.Field.HOUSING, "청년 월세 지원",
                List.of(checkAge(profile.age()), checkHousing(profile.housing())));
    }

    static SampleRecommendation employment(ChatAgeProfile.Summary profile) {
        return result("career-workshop", InterestProfile.Field.EMPLOYMENT, "청년 취업 준비 워크숍",
                List.of(checkAge(profile.age())));
    }

    private static SampleRecommendation result(String key, InterestProfile.Field category, String title, List<Check> checks) {
        String status = "조건 충족 가능";
        if (checks.stream().anyMatch(check -> check.match == Match.FAIL)) status = "조건 불일치";
        else if (checks.stream().anyMatch(check -> check.match == Match.UNKNOWN)) status = "추가 확인 필요";
        return new SampleRecommendation(key, category, title, status, checks.stream().map(Check::reason).toList());
    }

    private static Check checkAge(ChatAgeProfile.View age) {
        if (!"CONFIRMED".equals(age.state()) || age.years() == null ||
                age.ageBasis() != ChatAgeProfile.Basis.INTERNATIONAL || !AGE_DATE.equals(age.ageAsOf())) {
            return new Check(Match.UNKNOWN, AGE_DATE + " 기준 만 나이 확인 필요 (조건: 19~34세)");
        }
        boolean withinRange = age.years() >= 19 && age.years() <= 34;
        return new Check(withinRange ? Match.PASS : Match.FAIL,
                AGE_DATE + " 기준 만 " + age.years() + "세 · 19~34세 조건 " + (withinRange ? "충족" : "불일치"));
    }

    private static Check checkHousing(ChatAgeProfile.Housing housing) {
        if (housing == null || !"CONFIRMED".equals(housing.state()) || housing.value() == null) {
            return new Check(Match.UNKNOWN, "월세 거주 여부 확인 필요");
        }
        if ("MONTHLY_RENT".equals(housing.value())) return new Check(Match.PASS, "월세 거주 확인 · 조건 충족");
        return new Check(Match.FAIL, "확인한 주거 유형이 월세 조건과 불일치");
    }
}
