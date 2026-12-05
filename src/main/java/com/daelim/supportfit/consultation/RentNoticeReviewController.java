package com.daelim.supportfit.consultation;

import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
class RentNoticeReviewController {
    private final ChatAgeProfile profiles;
    private final JdbcTemplate jdbc;

    RentNoticeReviewController(ChatAgeProfile profiles, JdbcTemplate jdbc) {
        this.profiles = profiles;
        this.jdbc = jdbc;
    }

    @PostMapping(value="/chat/{id}/official-rent-review", consumes="application/json")
    @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    ResponseEntity<RentNoticeReview.Result> review(@PathVariable UUID id,
            @CookieValue(value="supportfit_chat", defaultValue="") String token,
            @RequestBody RentNoticeReview.Answers answers) {
        var age = profiles.summary(id, token).age();
        boolean available = Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from program p join data_source s on s.id=p.source_id
                    join program_version v on v.id=p.current_version_id
                    where v.id=? and s.enabled and v.verification_status='REVIEWED')
                """, Boolean.class, UUID.fromString("00000000-0000-4000-8000-000000000005")));
        if (!available) throw new ResponseStatusException(HttpStatus.CONFLICT);
        if (answers.birthYear() != null && (answers.birthYear() < 1000 || answers.birthYear() > 9999))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(RentNoticeReview.evaluate(age, answers));
    }
}
