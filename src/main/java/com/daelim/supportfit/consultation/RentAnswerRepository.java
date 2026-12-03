package com.daelim.supportfit.consultation;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class RentAnswerRepository {
    static final UUID NOTICE_VERSION = UUID.fromString("00000000-0000-4000-8000-000000000005");
    record State(int revision, RentNoticeReview.Answers answers) {}
    private final JdbcTemplate jdbc;
    RentAnswerRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    void requireAvailable() { requireAvailable(NOTICE_VERSION); }
    void requireAvailable(UUID version) {
        boolean available = Boolean.TRUE.equals(jdbc.queryForObject("""
                select exists(select 1 from program p join data_source s on s.id=p.source_id
                    join program_version v on v.id=p.current_version_id
                    where v.id=? and s.enabled and v.verification_status='REVIEWED')
                """, Boolean.class, version));
        if (!available) throw new ResponseStatusException(HttpStatus.CONFLICT);
    }
    State load(UUID id) {
        return jdbc.query("select * from rent_notice_answers where session_id=?", rs -> {
            if (!rs.next()) return new State(0, new RentNoticeReview.Answers(null, false, null, null));
            return new State(rs.getInt("revision"), new RentNoticeReview.Answers(
                    rs.getObject("birth_year", Integer.class), rs.getBoolean("skip_year"),
                    answer(rs.getString("separate_household")), answer(rs.getString("owns_home"))));
        }, id);
    }

    private static RentNoticeReview.Answer answer(String value) {
        return value == null ? null : RentNoticeReview.Answer.valueOf(value);
    }
    private static String name(RentNoticeReview.Answer value) { return value == null ? null : value.name(); }

    void save(UUID id, State state) {
        var a = state.answers();
        jdbc.update("""
                merge into rent_notice_answers(session_id, revision, birth_year, skip_year, separate_household, owns_home)
                key(session_id) values(?,?,?,?,?,?)
                """, id, state.revision(), a.birthYear(), a.skipYear(), name(a.separateHousehold()), name(a.ownsHome()));
    }
}
