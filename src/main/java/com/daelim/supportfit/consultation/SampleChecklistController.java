package com.daelim.supportfit.consultation;

import java.util.UUID;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping({"/chat/{id}/checklist", "/chat/{id}/sample-checklist"})
class SampleChecklistController {
    private final SampleChecklist checklist;
    SampleChecklistController(SampleChecklist checklist) { this.checklist = checklist; }

    @GetMapping
    public SampleChecklist.View get(@PathVariable UUID id, @RequestParam(defaultValue="rent") String program, @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return checklist.get(id, token, program);
    }

    @PutMapping(value="/{item}", consumes="application/json")
    public SampleChecklist.View update(@PathVariable UUID id, @PathVariable SampleChecklist.Item item,
            @RequestParam(defaultValue="rent") String program, @CookieValue(value="supportfit_chat", defaultValue="") String token, @Valid @RequestBody Change change) {
        return checklist.set(id, token, program, item, change.done(), change.expectedVersion());
    }

    record Change(@NotNull Boolean done, @Min(1) int expectedVersion) {}
}
