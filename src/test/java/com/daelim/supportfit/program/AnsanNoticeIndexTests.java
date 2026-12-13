package com.daelim.supportfit.program;

import com.daelim.supportfit.program.AnsanNoticeIndex.Board;
import com.daelim.supportfit.program.AnsanNoticeIndex.Entry;
import com.daelim.supportfit.program.AnsanNoticeIndex.Snapshot;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = "supportfit.privacy-version=index-test-v1")
class AnsanNoticeIndexTests {
    @Autowired AnsanNoticeIndex index;

    @Test void searchesBoardSnapshotsAndRollsBackInvalidImports() {
        var day = LocalDate.of(2026, 12, 1);
        var older = new Entry("123", day, "청년 일자리 &amp; 교육");
        var newer = new Entry("124", day.plusDays(1), "청년일자리 100%");
        index.replace(new Snapshot(Board.WWW13, Instant.now(), 2, List.of(older, newer)));
        index.replace(new Snapshot(Board.B0517, Instant.now(), 1, List.of(older)));

        assertThat(index.search("일자리 청년", null, 1, 1).total()).isEqualTo(3);
        var page = index.search("청년일자리", Board.WWW13, 2, 1);
        assertThat(page.total()).isEqualTo(2);
        assertThat(page.results()).singleElement().satisfies(item -> {
            assertThat(item.title()).isEqualTo("청년 일자리 & 교육");
            assertThat(item.url()).endsWith("bbs_code=WWW13&bbs_seq=123");
        });
        assertThat(index.search("%", null, 1, 10).total()).isOne();
        assertThatThrownBy(() -> index.replace(new Snapshot(Board.WWW13, Instant.now(), 2,
                List.of(newer, new Entry("bad", day, "invalid"))))).hasRootCauseInstanceOf(IllegalArgumentException.class);
        assertThat(index.search("", Board.WWW13, 1, 10).total()).isEqualTo(2);
        assertThat(index.coverage()).hasSize(2);
    }
}
