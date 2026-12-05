package com.daelim.supportfit.consultation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/chat/{session}")
class DocumentPreparationController {
    @GetMapping("/prepared-notices")
    ResponseEntity<List<DocumentPreparation.Summary>> overview(@PathVariable UUID session,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(preparation.overview(session, token));
    }

    record Change(@NotNull Boolean prepared, @NotNull @PositiveOrZero Integer revision) {}
    private final DocumentPreparation preparation;
    DocumentPreparationController(DocumentPreparation preparation) { this.preparation = preparation; }

    @GetMapping("/versions/{version}/documents")
    ResponseEntity<List<DocumentPreparation.Item>> read(@PathVariable UUID session, @PathVariable UUID version,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(preparation.read(session, token, version));
    }

    @GetMapping("/versions/{version}/steps")
    ResponseEntity<List<DocumentPreparation.Item>> steps(@PathVariable UUID session, @PathVariable UUID version,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(preparation.steps(session, token, version));
    }

    @PutMapping(value="/versions/{version}/steps/{step}", consumes="application/json")
    List<DocumentPreparation.Item> updateStep(@PathVariable UUID session, @PathVariable UUID version, @PathVariable UUID step,
            @CookieValue(value="supportfit_chat", defaultValue="") String token, @Valid @RequestBody Change change) {
        return preparation.update(session, token, version, step, change.prepared(), change.revision(), DocumentPreparation.Kind.STEP);
    }

    @PutMapping(value="/versions/{version}/documents/{document}", consumes="application/json")
    List<DocumentPreparation.Item> update(@PathVariable UUID session, @PathVariable UUID version, @PathVariable UUID document,
            @CookieValue(value="supportfit_chat", defaultValue="") String token, @Valid @RequestBody Change change) {
        return preparation.update(session, token, version, document, change.prepared(), change.revision());
    }
}
