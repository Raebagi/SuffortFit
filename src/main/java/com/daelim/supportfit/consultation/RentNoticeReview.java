package com.daelim.supportfit.consultation;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

final class RentNoticeReview {
    enum Answer { YES, NO, UNKNOWN }
    record Answers(Integer birthYear, boolean skipYear, Answer separateHousehold, Answer ownsHome) {}
    record Result(String status, String next, List<String> reasons) {}

    static Result evaluate(ChatAgeProfile.View age, Answers input) {
        var reasons = new ArrayList<String>();
        Boolean yearMatches = null;
        if (age != null && age.birthYear() != null && "CONFIRMED".equals(age.state())) {
            yearMatches = eligibleYear(age.birthYear());
        } else if (input.birthYear() != null) {
            yearMatches = eligibleYear(input.birthYear());
        } else if ("CONFIRMED".equals(age.state()) && age.ageBasis() == ChatAgeProfile.Basis.INTERNATIONAL
                && age.years() != null && age.ageAsOf() != null) {
            LocalDate latest = age.ageAsOf().minusYears(age.years());
            int earliestYear = age.ageAsOf().minusYears(age.years() + 1L).plusDays(1).getYear();
            if (eligibleYear(earliestYear) == eligibleYear(latest.getYear())) {
                yearMatches = eligibleYear(latest.getYear());
            }
        }
        if (yearMatches == null && !input.skipYear()) return question("YEAR", reasons);
        if (Boolean.FALSE.equals(yearMatches)) return mismatch("출생연도가 공고 기준(1991~2007년)을 벗어납니다.", reasons);
        reasons.add(yearMatches == null ? "출생연도 확인을 건너뛰었습니다." : "공고의 출생연도 조건에 맞습니다.");
        if (input.separateHousehold() == null) return question("SEPARATE", reasons);
        if (input.separateHousehold() == Answer.NO) return mismatch("부모와 별도 거주해야 합니다.", reasons);
        reasons.add(input.separateHousehold() == Answer.YES ? "부모와 따로 거주한다고 답했습니다." : "부모와 별도 거주 여부를 확인해야 합니다.");
        if (input.ownsHome() == null) return question("OWNER", reasons);
        if (input.ownsHome() == Answer.YES) return mismatch("무주택 청년 대상 공고입니다.", reasons);
        reasons.add(input.ownsHome() == Answer.NO ? "주택을 소유하지 않았다고 답했습니다." : "무주택 여부를 확인해야 합니다.");
        reasons.add("청년가구와 원가구의 소득·재산 등 나머지 요건은 첨부 공고문에서 확인하세요.");
        reasons.add("개인의 세후 월급만으로 가구 소득 요건을 판단할 수 없습니다.");
        return new Result("추가 확인 필요", null, reasons);
    }

    private static boolean eligibleYear(int year) { return year >= 1991 && year <= 2007; }
    private static Result question(String next, List<String> reasons) { return new Result("정보 확인 중", next, reasons); }
    private static Result mismatch(String reason, List<String> reasons) {
        reasons.add(reason);
        return new Result("조건 불일치", null, reasons);
    }
}
