package com.daelim.supportfit.program;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties="supportfit.ansan.initial-delay=PT24H")
@Transactional
class OfficialNoticeDetailTests {
    @Autowired OfficialNoticeController notices;
    private OfficialNoticeCatalog.Notice rentNotice() {
        return notices.notices().stream().filter(n -> n.category().equals("HOUSING")).findFirst().orElseThrow();
    }
    @Autowired JdbcTemplate jdbc;

    @Test
    void returnsOrderedEvidenceForPublishedVersionOnly() {
        var notice = rentNotice();
        var detail = notices.detail(notice.versionId());
        assertThat(detail.officialUrl()).isEqualTo(notice.officialUrl());
        assertThat(detail.evidence()).hasSize(3);
        assertThat(detail.evidence().get(0)).startsWith("지원 대상");
        assertThat(detail.evidence().get(2)).contains("첨부 공고문");
        assertThatThrownBy(() -> notices.detail(UUID.randomUUID())).isInstanceOf(ResponseStatusException.class);
        jdbc.update("update program_version set verification_status='DRAFT' where id=?", notice.versionId());
        assertThatThrownBy(() -> notices.detail(notice.versionId())).isInstanceOf(ResponseStatusException.class);
    }
}
