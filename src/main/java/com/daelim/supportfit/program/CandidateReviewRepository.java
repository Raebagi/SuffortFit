package com.daelim.supportfit.program;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.web.server.ResponseStatusException;

@Repository
class CandidateReviewRepository {
    enum State { PENDING, SELECTED, EXCLUDED, PUBLISHED }
    record Candidate(UUID source, String externalId, String title, String officialUrl,
                     OffsetDateTime lastSeenAt, int revision) {}
    private final JdbcTemplate jdbc;
    CandidateReviewRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    List<Candidate> list(State state) {
        return jdbc.query("""
                select source_id,external_id,title,official_url,last_seen_at,revision from notice_discovery_candidate
                where review_state=? order by last_seen_at desc,source_id,external_id
                """, (r,n) -> new Candidate(r.getObject(1,UUID.class),r.getString(2),r.getString(3),r.getString(4),
                r.getObject(5,OffsetDateTime.class),r.getInt(6)), state.name());
    }

    void update(UUID source, String externalId, int revision, State state) {
        if (state == State.PUBLISHED) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        int updated = jdbc.update("""
                update notice_discovery_candidate set review_state=?,revision=revision+1
                where source_id=? and external_id=? and revision=?
                """, state.name(), source, externalId, revision);
        if (updated == 0) throw new ResponseStatusException(HttpStatus.CONFLICT);
    }
}
