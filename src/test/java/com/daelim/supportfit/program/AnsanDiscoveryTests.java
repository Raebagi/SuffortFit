package com.daelim.supportfit.program;

import java.time.Instant;
import java.util.UUID;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Transactional
class AnsanDiscoveryTests {
    @Autowired DiscoveryRepository repository;
    @Autowired JdbcTemplate jdbc;

    @Test void repeatedDiscoveryUpdatesOneCandidateAndLeavesReviewedCatalogUntouched() {
        var page = Jsoup.parse("""
                <table><tr><td><a onclick='fnGoDetail( 1688576 ); return false;'>청년 지원</a>
                <a onclick='fnGoDetail(1688576); return false;'>중복</a>
                <a onclick='fnGoDetail(1667910); return false;'>이미 등록한 월세 지원</a>
                <a onclick='other(123)'>외부 링크</a></td></tr></table>
                """);
        var rows = AnsanDiscovery.parse(page);
        assertThat(rows).hasSize(2);
        repository.save(UUID.randomUUID(), rows, Instant.now());
        repository.save(UUID.randomUUID(), rows, Instant.now());
        repository.record(UUID.randomUUID(), Instant.now(), "FAILED", 0, "UNAVAILABLE");
        assertThat(jdbc.queryForList("select title from notice_discovery_candidate", String.class))
                .containsExactly("청년 지원");
        assertThat(jdbc.queryForObject("select count(*) from program where external_id='WWW13/1688576'", Integer.class)).isZero();
    }
}
