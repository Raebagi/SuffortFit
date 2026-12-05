package com.daelim.supportfit.program;

import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class DiscoveryRepository {
    private final JdbcTemplate jdbc;
    private static final UUID SOURCE = UUID.fromString("00000000-0000-4000-8000-000000000001");
    DiscoveryRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    boolean enabled() {
        return Boolean.TRUE.equals(jdbc.queryForObject("select enabled from data_source where id=?", Boolean.class, SOURCE));
    }

    @Transactional
    public void save(UUID run, List<AnsanDiscovery.Candidate> candidates, java.time.Instant started) {
        if (!enabled()) return;
        for (var item : candidates) {
            jdbc.update("""
                    merge into notice_discovery_candidate c
                    using (select cast(? as uuid) source_id, cast(? as varchar) external_id,
                                  cast(? as varchar) title, cast(? as varchar) official_url) v
                    on c.source_id=v.source_id and c.external_id=v.external_id
                    when matched and c.title<>v.title then update set title=v.title, last_seen_at=current_timestamp,
                        review_state='PENDING', revision=c.revision+1
                    when matched then update set last_seen_at=current_timestamp
                    when not matched and not exists(select 1 from program p
                        where p.source_id=v.source_id and p.external_id=v.external_id)
                    then insert(source_id,external_id,title,official_url) values(v.source_id,v.external_id,v.title,v.official_url)
                    """, SOURCE, "WWW13/" + item.number(), item.title(), item.url());
        }
        record(run, started, "SUCCEEDED", candidates.size(), null);
        jdbc.update("update data_source set last_successful_sync_at=current_timestamp where id=?", SOURCE);
    }

    void record(UUID run, java.time.Instant started, String status, int processed, String error) {
        jdbc.update("""
                insert into ingestion_run(id,source_id,started_at,finished_at,status,processed_count,failed_count,error_code)
                values(?,?,?,current_timestamp,?,?,?,?)
                """, run, SOURCE, started, status, processed, error == null ? 0 : 1, error);
    }
}
