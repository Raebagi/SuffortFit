package com.daelim.supportfit.api.error;

import java.util.List;

public record ApiErrorResponse(ErrorBody error) {
    public record ErrorBody(String code, String message, List<FieldDetail> details, String traceId) {}

    public record FieldDetail(String field, String reason) {}
}
