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

    @Test void publicRegionFilterReflectsOnlyTheReviewedRegionRestriction() {
        var notice = rentNotice();
        assertThat(notice.ansanOnly()).isTrue();
        jdbc.update("delete from program_region where program_version_id=?", notice.versionId());
        assertThat(rentNotice().ansanOnly()).isFalse();
    }

    @Test
    void recruitmentFilterUsesVerifiedPeriodAndKeepsUncertainNoticesSeparate() {
        var version = rentNotice().versionId();
        var today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Seoul"));
        jdbc.update("update program_version set start_date=?,end_date=?,period_type='FIXED',period_check_result=null where id=?",
                today, today, version);
        assertThat(rentNotice().recruitmentStatus()).isEqualTo(OfficialNoticeCatalog.RecruitmentStatus.OPEN);
        jdbc.update("update program_version set start_date=?,end_date=? where id=?", today.plusDays(1), today.plusDays(2), version);
        assertThat(rentNotice().recruitmentStatus()).isEqualTo(OfficialNoticeCatalog.RecruitmentStatus.UPCOMING);
        jdbc.update("update program_version set start_date=?,end_date=? where id=?", today.minusDays(2), today.minusDays(1), version);
        assertThat(rentNotice().recruitmentStatus()).isEqualTo(OfficialNoticeCatalog.RecruitmentStatus.CLOSED);
        jdbc.update("update program_version set period_check_result='CHANGED' where id=?", version);
        assertThat(rentNotice().recruitmentStatus()).isEqualTo(OfficialNoticeCatalog.RecruitmentStatus.UNKNOWN);
    }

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
