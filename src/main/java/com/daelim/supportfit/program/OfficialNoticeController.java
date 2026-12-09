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

    record Step(UUID id, int ordinal, String title, String description, UUID evidenceChunkId) {}
    record Detail(String title, String officialUrl, String applicationUrl, OffsetDateTime verifiedAt,
                  List<String> evidence, List<String> documents, List<Step> steps) {}

    @GetMapping("/api/v1/official-notices/versions/{versionId}")
    @Transactional(readOnly = true, isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Detail detail(@PathVariable UUID versionId) {
        var documents = jdbc.queryForList("""
                select d.name from program_document d join evidence_chunk e on e.id=d.evidence_chunk_id
                where d.program_version_id=? order by e.ordinal,d.name
                """, String.class, versionId);
        var evidence = jdbc.queryForList("""
                select e.text from evidence_chunk e where e.program_version_id=?
                and not exists(select 1 from program_document d where d.evidence_chunk_id=e.id)
                and not exists(select 1 from program_step s where s.evidence_chunk_id=e.id)
                order by e.ordinal
                """,
                String.class, versionId);
        var steps = jdbc.query("""
                select id,ordinal,title,description,evidence_chunk_id from program_step
                where program_version_id=? order by ordinal
                """, (row, index) -> new Step(row.getObject(1, UUID.class), row.getInt(2),
                row.getString(3), row.getString(4), row.getObject(5, UUID.class)), versionId);
        return jdbc.query("""
                select v.title,v.official_url,v.application_url,v.last_verified_at from program_version v
                join program p on p.id=v.program_id join data_source s on s.id=p.source_id
                where v.id=? and s.enabled and v.verification_status='REVIEWED'
                """, (row, index) -> new Detail(row.getString("title"), row.getString("official_url"), row.getString("application_url"),
                row.getObject("last_verified_at", OffsetDateTime.class), evidence, documents, steps), versionId)
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @GetMapping("/api/v1/official-notices")
    public List<OfficialNoticeCatalog.Notice> notices() { return catalog.notices(); }
}
