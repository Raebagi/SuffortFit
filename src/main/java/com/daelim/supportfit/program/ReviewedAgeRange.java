package com.daelim.supportfit.program;

import java.time.LocalDate;

public record ReviewedAgeRange(Integer min, Integer max, LocalDate asOf) {
    public ReviewedAgeRange {
        if (min == null || max == null || asOf == null || min < 0 || max > 120 || min > max) {
            throw new IllegalArgumentException("공고 기준일과 만 나이 범위를 확인해주세요.");
        }
    }
}
