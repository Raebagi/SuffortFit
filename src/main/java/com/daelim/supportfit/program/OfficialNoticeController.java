package com.daelim.supportfit.program;

import java.time.OffsetDateTime;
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

    private final OfficialNoticeCatalog catalog;
    OfficialNoticeController(JdbcTemplate jdbc, OfficialNoticeCatalog catalog) {
        this.jdbc = jdbc;
        this.catalog = catalog;
    }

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
    public List<OfficialNoticeCatalog.Notice> notices() { return catalog.notices(); }
}