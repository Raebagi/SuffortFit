package com.daelim.supportfit.consultation;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ReviewSnapshots {
    record Snapshot(int revision, UUID noticeVersion, String title, String officialUrl, String status,
                    List<String> reasons, OffsetDateTime evaluatedAt, boolean stale) {}
    private final JdbcTemplate jdbc;
    ReviewSnapshots(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    void save(UUID id, int revision, int profileVersion, RentNoticeReview.Result result) {
        jdbc.update("""
                insert into rent_review_snapshot(session_id, revision, profile_version, notice_version, result_status, reasons)
                values(?,?,?,?,?,?)
                """, id, revision, profileVersion, RentAnswerRepository.NOTICE_VERSION,
                result.status(), String.join("\n", result.reasons()));
    }

    List<Snapshot> list(UUID id) {
        return jdbc.query("""
                select r.*, v.title, v.official_url,
                  (r.profile_version <> c.profile_version or r.revision <> a.revision
                    or p.current_version_id is distinct from r.notice_version or not s.enabled
                    or v.verification_status <> 'REVIEWED') as stale
                from rent_review_snapshot r join consultation_session c on c.id=r.session_id
                join rent_notice_answers a on a.session_id=r.session_id
                join program_version v on v.id=r.notice_version join program p on p.id=v.program_id
                join data_source s on s.id=p.source_id
                where r.session_id=? order by r.revision desc
                """, (rs, n) -> new Snapshot(rs.getInt("revision"), rs.getObject("notice_version", UUID.class),
                rs.getString("title"), rs.getString("official_url"), rs.getString("result_status"),
                rs.getString("reasons").lines().toList(), rs.getObject("evaluated_at", OffsetDateTime.class),
                rs.getBoolean("stale")), id);
    }
}
