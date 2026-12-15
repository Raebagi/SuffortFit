package com.daelim.supportfit.consultation;

import com.daelim.supportfit.program.AnsanNoticeIndex.Board;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/chat/{id}/candidate-documents")
class CandidateDocumentController {
    private final CandidateDocuments documents;

    CandidateDocumentController(CandidateDocuments documents) { this.documents = documents; }

    record Update(@NotNull Board board, @NotNull @Pattern(regexp="[0-9]{1,12}") String number,
                  @NotNull Instant revision, @NotNull Integer position, @NotNull Boolean done) {}

    @GetMapping
    ResponseEntity<List<CandidateDocuments.Checklist>> list(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(documents.list(id, token));
    }

    @GetMapping("/{board}/{number}")
    ResponseEntity<CandidateDocuments.Checklist> current(@PathVariable UUID id, @PathVariable Board board,
            @PathVariable @Pattern(regexp="[0-9]{1,12}") String number,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(documents.current(id, token, board, number));
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void mark(@PathVariable UUID id, @CookieValue(value="supportfit_chat", defaultValue="") String token,
              @Valid @RequestBody Update update) {
        documents.mark(id, token, update.board(), update.number(), update.revision(), update.position(), update.done());
    }
}
