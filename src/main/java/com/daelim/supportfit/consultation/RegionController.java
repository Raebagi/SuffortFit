package com.daelim.supportfit.consultation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
class RegionController {
    record Change(@Min(1) int expectedProfileVersion, @NotNull RegionProfile.Region region) {}
    private final RegionProfile regions;
    RegionController(RegionProfile regions) { this.regions = regions; }

    @PatchMapping(value="/chat/{id}/region", consumes="application/json")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void update(@PathVariable UUID id, @CookieValue(value="supportfit_chat", defaultValue="") String token,
                @Valid @RequestBody Change change) {
        regions.update(id, token, change.expectedProfileVersion(), change.region());
    }
}
