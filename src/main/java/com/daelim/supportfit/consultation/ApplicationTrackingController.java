package com.daelim.supportfit.consultation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/chat/{session}/versions/{version}/submission")
class ApplicationTrackingController {
    private final ApplicationTracking tracking;
    ApplicationTrackingController(ApplicationTracking tracking) { this.tracking = tracking; }

    record Change(@NotNull ApplicationRecord.Status status, @NotNull @PositiveOrZero Integer revision) {}

    @GetMapping
    ResponseEntity<ApplicationRecord.View> read(@PathVariable UUID session, @PathVariable UUID version,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(tracking.read(session, token, version));
    }

    @PutMapping(consumes = "application/json")
    ResponseEntity<ApplicationRecord.View> change(@PathVariable UUID session, @PathVariable UUID version,
            @CookieValue(value="supportfit_chat", defaultValue="") String token, @Valid @RequestBody Change change) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(
                tracking.update(session, token, version, change.revision(), change.status()));
    }
}
