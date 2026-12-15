package com.daelim.supportfit.consultation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
class InterviewController {
    record Change(@NotNull InterviewGuidance.Answer answer, @NotNull @PositiveOrZero Integer revision) {}
    private final InterviewGuidance guidance;
    InterviewController(InterviewGuidance guidance) { this.guidance = guidance; }

    @PutMapping(value="/chat/{id}/interview-review/{field}", consumes="application/json")
    List<ChatController.Entry> answer(@PathVariable UUID id, @PathVariable InterviewGuidance.Field field,
            @CookieValue(value="supportfit_chat", defaultValue="") String token, @Valid @RequestBody Change change) {
        return guidance.answer(id, token, field, change.answer(), change.revision());
    }
}
