package com.daelim.supportfit.consultation;

import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class RentNoticeReviewController {
    private final ChatAgeProfile profiles;
    private final RentAnswerRepository repository;

    private final RentConversation conversation;

    RentNoticeReviewController(ChatAgeProfile profiles, RentAnswerRepository repository, RentConversation conversation) {
        this.conversation = conversation;
        this.profiles = profiles;
        this.repository = repository;
    }

    @PostMapping(value="/chat/{id}/official-rent-review", consumes="application/json")
    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    ResponseEntity<RentNoticeReview.Result> review(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token,
            @RequestBody RentNoticeReview.Answers answers) {
        var age = profiles.summary(id, token).age();
        repository.requireAvailable();
        validate(answers);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(RentNoticeReview.evaluate(age, answers));
    }
    @GetMapping("/chat/{id}/official-rent-review/history")
    ResponseEntity<RentConversation.View> history(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(conversation.read(id, token));
    }

    @PostMapping(value="/chat/{id}/official-rent-review/history", consumes="application/json")
    ResponseEntity<RentConversation.View> change(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token,
            @RequestBody RentConversation.Change change) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(conversation.change(id, token, change));
    }

    @GetMapping("/chat/{id}/official-rent-review/snapshots")
    ResponseEntity<java.util.List<ReviewSnapshots.Snapshot>> snapshots(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(conversation.snapshots(id, token));
    }

    static void validate(RentNoticeReview.Answers answers) {
        if (answers.birthYear() != null && (answers.birthYear() < 1000 || answers.birthYear() > 9999))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }
}
