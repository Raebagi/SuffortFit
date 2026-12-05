package com.daelim.supportfit.program;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class OfficialNoticeController {
    private final JdbcTemplate jdbc;

    OfficialNoticeController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    record Notice(String title, String agency, String officialUrl, LocalDate start, LocalDate end,
                  String status, OffsetDateTime verifiedAt, OffsetDateTime periodCheckedAt,
                  String periodCheckResult, OffsetDateTime periodAttemptedAt, UUID versionId) {}

    record Detail(String title, String officialUrl, OffsetDateTime verifiedAt, List<String> evidence) {}

    @GetMapping("/api/v1/official-notices/versions/{versionId}")
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Detail detail(@PathVariable UUID versionId) {
        var evidence = jdbc.queryForList("select text from evidence_chunk where program_version_id=? order by ordinal",
                String.class, versionId);
        return jdbc.query("""
                select v.title,v.official_url,v.last_verified_at from program_version v
                join program p on p.id=v.program_id join data_source s on s.id=p.source_id
                where v.id=? and s.enabled and v.verification_status='REVIEWED'
                """, (row, index) -> new Detail(row.getString("title"), row.getString("official_url"),
                row.getObject("last_verified_at", OffsetDateTime.class), evidence), versionId)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/api/v1/official-notices")
    public List<Notice> notices() {
        return jdbc.query("""
                select v.* from program p join data_source s on s.id=p.source_id
                join program_version v on v.id=p.current_version_id
                where s.enabled and v.verification_status='REVIEWED'
                order by v.last_verified_at desc, p.id
                """, (row, index) -> {
            var start = row.getObject("start_date", LocalDate.class);
            var end = row.getObject("end_date", LocalDate.class);
            var today = LocalDate.now(ZoneId.of(row.getString("timezone")));
            String status = "접수 상태 확인 필요";
            if (end != null && today.isAfter(end)) status = "접수 마감";
            else if (start != null && today.isBefore(start)) status = "접수 예정";
            String result = row.getString("period_check_result");
            if (result != null && !"MATCHED".equals(result)) status = "접수 상태 확인 필요";
            return new Notice(row.getString("title"), row.getString("agency"), row.getString("official_url"),
                    start, end, status, row.getObject("last_verified_at", OffsetDateTime.class),
                    row.getObject("period_checked_at", OffsetDateTime.class), result,
                    row.getObject("period_attempted_at", OffsetDateTime.class), row.getObject("id", UUID.class));
        });
    }
}
