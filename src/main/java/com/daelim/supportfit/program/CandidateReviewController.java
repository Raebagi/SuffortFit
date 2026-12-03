package com.daelim.supportfit.program;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/internal/discovery-candidates")
class CandidateReviewController {
    private final CandidateReviewRepository candidates;
    private final String key;
    CandidateReviewController(CandidateReviewRepository candidates, @Value("${supportfit.review-key:}") String key) {
        this.candidates = candidates;
        this.key = key;
    }

    private void authorize(String submitted) {
        if (key.isBlank()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        if (!MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8), submitted.getBytes(StandardCharsets.UTF_8)))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @GetMapping
    ResponseEntity<List<CandidateReviewRepository.Candidate>> list(@RequestParam CandidateReviewRepository.State state,
            @RequestHeader(value="X-Review-Key", defaultValue="") String submitted) {
        authorize(submitted);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(candidates.list(state));
    }

    record Change(@NotNull UUID source, @NotBlank @Size(max=64) String externalId, @Min(1) int revision,
                  @NotNull CandidateReviewRepository.State state) {}

    @PutMapping(consumes="application/json")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void change(@Valid @RequestBody Change change, @RequestHeader(value="X-Review-Key", defaultValue="") String submitted) {
        authorize(submitted);
        candidates.update(change.source(), change.externalId(), change.revision(), change.state());
    }
}
