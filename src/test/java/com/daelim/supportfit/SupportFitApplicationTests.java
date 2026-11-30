package com.daelim.supportfit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class SupportFitApplicationTests {

    @Test
    void initializesProgramCatalog(@Autowired JdbcTemplate jdbc) {
        assertThat(jdbc.queryForList(
                "select table_name from information_schema.tables where table_schema = 'PUBLIC'",
                String.class)).contains("DATA_SOURCE", "INGESTION_RUN", "PROGRAM", "PROGRAM_VERSION",
                "EVIDENCE_CHUNK", "ELIGIBILITY_NODE", "PROGRAM_DOCUMENT", "PROGRAM_STEP",
                "REGION", "PROGRAM_REGION");
    }

}
