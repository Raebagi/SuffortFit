package com.daelim.supportfit.consultation;

import jakarta.validation.Valid;
import com.daelim.supportfit.consultation.InterestProfile.Field;
import jakarta.validation.constraints.*;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
class InterestController {
    private final InterestProfile profile;
    InterestController(InterestProfile profile) { this.profile = profile; }

    record Change(@Min(1) int expectedProfileVersion, @NotNull @Size(max=5) List<@NotNull Field> interests) {}

    @PatchMapping(value="/chat/{id}/interests", consumes="application/json")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void update(@PathVariable UUID id, @CookieValue(value="supportfit_chat", defaultValue="") String token,
                       @Valid @RequestBody Change change) {
        profile.update(id, token, change.expectedProfileVersion(), change.interests());
    }
}
