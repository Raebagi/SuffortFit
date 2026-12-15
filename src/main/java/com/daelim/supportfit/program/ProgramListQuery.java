package com.daelim.supportfit.program;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record ProgramListQuery(
        @Min(value = 1, message = "1 이상이어야 합니다.")
        @Max(value = 100, message = "100 이하여야 합니다.")
        Integer limit) {

    public ProgramListQuery {
        if (limit == null) {
            limit = 20;
        }
    }
}
