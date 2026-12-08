package com.daelim.supportfit.program;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class OfficialNoticeCatalog {
    private final JdbcTemplate jdbc;
    OfficialNoticeCatalog(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public record Notice(String category, String title, String agency, String officialUrl, LocalDate start, LocalDate end,
                  String status, OffsetDateTime verifiedAt, OffsetDateTime periodCheckedAt,
                  String periodCheckResult, OffsetDateTime periodAttemptedAt, UUID versionId, RecruitmentStatus recruitmentStatus,
                  boolean ansanOnly) {}

    public enum RecruitmentStatus {
        OPEN("공고상 접수 기간 내"), UPCOMING("접수 예정"), CLOSED("접수 마감"), UNKNOWN("접수 상태 확인 필요");

        final String label;
        RecruitmentStatus(String label) { this.label = label; }
    }

    public boolean allEnabledSourcesFailed() {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                select count(*) > 0 and count(*) = count(case when last_status='FAILED' then 1 end)
                from (select (select r.status from ingestion_run r where r.source_id=s.id
                       and r.finished_at is not null order by r.finished_at desc,r.id desc fetch first 1 row only) last_status
                      from data_source s where s.enabled) statuses
                """, Boolean.class));
    }

    public List<Notice> notices() {
        return notices(false);
    }

    public List<Notice> notices(boolean outsideAnsan) {
        return jdbc.query("""
                select v.*, restricted.program_version_id is not null as ansan_only
                from program p join data_source s on s.id=p.source_id join program_version v on v.id=p.current_version_id
                left join (select program_version_id from program_region group by program_version_id
                    having count(*)=1 and min(region_code)='ANSAN') restricted on restricted.program_version_id=v.id
                where s.enabled and v.verification_status='REVIEWED' and (not ? or restricted.program_version_id is null)
                order by v.last_verified_at desc, p.id
                """, (row, index) -> {
            var start = row.getObject("start_date", LocalDate.class);
            var end = row.getObject("end_date", LocalDate.class);
            var today = LocalDate.now(ZoneId.of(row.getString("timezone")));
            RecruitmentStatus status = RecruitmentStatus.UNKNOWN;
            if (end != null && today.isAfter(end)) status = RecruitmentStatus.CLOSED;
            else if (start != null && today.isBefore(start)) status = RecruitmentStatus.UPCOMING;
            else if (start != null && end != null && "FIXED".equals(row.getString("period_type"))) status = RecruitmentStatus.OPEN;
            String result = row.getString("period_check_result");
            if (result != null && !"MATCHED".equals(result)) status = RecruitmentStatus.UNKNOWN;
            return new Notice(row.getString("category"), row.getString("title"), row.getString("agency"), row.getString("official_url"),
                    start, end, status.label, row.getObject("last_verified_at", OffsetDateTime.class),
                    row.getObject("period_checked_at", OffsetDateTime.class), result,
                    row.getObject("period_attempted_at", OffsetDateTime.class), row.getObject("id", UUID.class), status, row.getBoolean("ansan_only"));
        }, outsideAnsan);
    }
}
