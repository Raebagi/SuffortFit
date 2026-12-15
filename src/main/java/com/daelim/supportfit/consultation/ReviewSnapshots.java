package com.daelim.supportfit.consultation;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class ReviewSnapshots {
    record Snapshot(int revision, UUID noticeVersion, UUID programId, String title, String officialUrl, String status,
                    List<String> reasons, OffsetDateTime evaluatedAt, boolean stale) {}
    private final JdbcTemplate jdbc;
    ReviewSnapshots(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    void save(UUID id, UUID version, int revision, int profileVersion, String status, List<String> reasons) {
        jdbc.update("""
                insert into official_review_snapshot(session_id, revision, profile_version, notice_version, result_status, reasons)
                values(?,?,?,?,?,?)
                """, id, revision, profileVersion, version, status, String.join("\n", reasons));
    }

    void lockSession(UUID id) {
        jdbc.queryForObject("select id from consultation_session where id=? for update", UUID.class, id);
    }

    void recordMatches(UUID id, int profileVersion, List<OfficialMatches.Candidate> candidates) {
        var recorded = jdbc.queryForList("""
                select notice_version from official_review_snapshot where session_id=? and profile_version=?
                """, UUID.class, id, profileVersion);
        for (var candidate : candidates) {
            var version = candidate.notice().versionId();
            if (candidate.guided() || candidate.interview() != null || recorded.contains(version)) continue;
            save(id, version, profileVersion, profileVersion, candidate.assessment(), candidate.reasons());
        }
    }

    List<Snapshot> list(UUID id, UUID version) {
        return jdbc.query("""
                select r.*, v.program_id, v.title, v.official_url,
                  (r.profile_version <> c.profile_version or r.revision <> coalesce(
                    case when r.notice_version=? then a.revision when r.notice_version=? then i.revision else c.profile_version end,0)
                    or p.current_version_id is distinct from r.notice_version or not s.enabled
                    or v.verification_status <> 'REVIEWED') as stale
                from official_review_snapshot r join consultation_session c on c.id=r.session_id
                left join rent_notice_answers a on a.session_id=r.session_id
                left join (select session_id,max(revision) revision from interview_answer group by session_id) i on i.session_id=r.session_id
                join program_version v on v.id=r.notice_version join program p on p.id=v.program_id
                join data_source s on s.id=p.source_id
                where r.session_id=? and r.notice_version=coalesce(?,r.notice_version)
                order by r.evaluated_at desc,r.revision desc,r.notice_version
                """, (rs, n) -> new Snapshot(rs.getInt("revision"), rs.getObject("notice_version", UUID.class),
                rs.getObject("program_id", UUID.class), rs.getString("title"), rs.getString("official_url"), rs.getString("result_status"),
                rs.getString("reasons").lines().toList(), rs.getObject("evaluated_at", OffsetDateTime.class),
                rs.getBoolean("stale")), RentAnswerRepository.NOTICE_VERSION, SampleChecklist.INTERVIEW_VERSION, id, version);
    }
}
