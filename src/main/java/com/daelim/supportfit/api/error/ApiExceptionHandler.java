package com.daelim.supportfit.api.error;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiErrorResponse resourceNotFound() {
        return new ApiErrorResponse(new ApiErrorResponse.ErrorBody(
                "RESOURCE_NOT_FOUND", "요청한 대상을 찾을 수 없습니다.", List.of(), UUID.randomUUID().toString()));
    }
}
