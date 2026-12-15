package com.daelim.supportfit.api.error;

import java.util.List;
import java.util.UUID;
import com.daelim.supportfit.consultation.ConsultationSessionService.ConsentRequiredException;
import com.daelim.supportfit.consultation.ConsultationSessionService.InvalidSessionException;
import com.daelim.supportfit.consultation.ConsultationSessionService.SessionNotFoundException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(com.daelim.supportfit.consultation.DataUnavailableException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public ApiErrorResponse unavailableData() {
        return new ApiErrorResponse(new ApiErrorResponse.ErrorBody("DATA_UNAVAILABLE",
                "공식 출처에 연결할 수 없습니다. 잠시 후 다시 확인해주세요.", List.of(), UUID.randomUUID().toString()));
    }

    @ExceptionHandler(com.daelim.supportfit.consultation.ProcessingTimeout.class)
    @ResponseStatus(HttpStatus.GATEWAY_TIMEOUT)
    public ApiErrorResponse processingTimeout() {
        return new ApiErrorResponse(new ApiErrorResponse.ErrorBody("PROCESSING_TIMEOUT",
                "응답 시간이 초과되었습니다. 같은 메시지를 다시 보내주세요.", List.of(), UUID.randomUUID().toString()));
    }

    @ExceptionHandler(RateLimitExceeded.class)
    public ResponseEntity<ApiErrorResponse> limited(RateLimitExceeded exception) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .header("Retry-After", Long.toString(exception.retryAfter()))
                .body(new ApiErrorResponse(new ApiErrorResponse.ErrorBody("RATE_LIMITED",
                        "잠시 후 다시 시도해주세요.", List.of(), UUID.randomUUID().toString())));
    }

    @ExceptionHandler(ConsentRequiredException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    public ApiErrorResponse consentRequired() {
        return new ApiErrorResponse(new ApiErrorResponse.ErrorBody(
                "CONSENT_REQUIRED", "현재 개인정보 안내에 동의해주세요.", List.of(), UUID.randomUUID().toString()));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiErrorResponse> unreadableBody(HttpMessageNotReadableException exception) {
        if (exception.getCause() instanceof MismatchedInputException mismatch) {
            String field = mismatch instanceof UnrecognizedPropertyException unknown
                    ? unknown.getPropertyName() : mismatch.getPath().stream()
                    .map(reference -> reference.getPropertyName()).filter(java.util.Objects::nonNull)
                    .collect(java.util.stream.Collectors.joining("."));
            if (!field.isEmpty()) {
                var detail = new ApiErrorResponse.FieldDetail(field, "필드명과 값의 형식을 확인해주세요.");
                return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(new ApiErrorResponse(
                        new ApiErrorResponse.ErrorBody("VALIDATION_ERROR", "입력값을 확인해주세요.",
                                List.of(detail), UUID.randomUUID().toString())));
            }
        }
        return ResponseEntity.badRequest().body(new ApiErrorResponse(new ApiErrorResponse.ErrorBody(
                "BAD_REQUEST", "JSON 요청 본문을 확인해주세요.", List.of(), UUID.randomUUID().toString())));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    public ApiErrorResponse invalidFields(MethodArgumentNotValidException exception) {
        var details = exception.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiErrorResponse.FieldDetail(error.getField(),
                        error.isBindingFailure() ? "입력 형식을 확인해주세요." : error.getDefaultMessage()))
                .toList();
        return new ApiErrorResponse(new ApiErrorResponse.ErrorBody(
                "VALIDATION_ERROR", "입력값을 확인해주세요.", details, UUID.randomUUID().toString()));
    }

    @ExceptionHandler(InvalidSessionException.class)
    public ResponseEntity<ApiErrorResponse> invalidSession() {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header("WWW-Authenticate", "Bearer")
                .body(new ApiErrorResponse(new ApiErrorResponse.ErrorBody(
                        "INVALID_SESSION", "유효한 상담 세션이 필요합니다.", List.of(), UUID.randomUUID().toString())));
    }

    @ExceptionHandler({NoResourceFoundException.class, SessionNotFoundException.class})
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ApiErrorResponse resourceNotFound() {
        return new ApiErrorResponse(new ApiErrorResponse.ErrorBody(
                "RESOURCE_NOT_FOUND", "요청한 대상을 찾을 수 없습니다.", List.of(), UUID.randomUUID().toString()));
    }
}
