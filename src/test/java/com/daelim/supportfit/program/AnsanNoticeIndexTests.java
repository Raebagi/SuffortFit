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
        String table = "<table><tr><th>제목</th><td>청년일자리 100%</td></tr>"
                + "<tr><th>내용</th><td>지원 대상 : 안산 시민 만 65세 이상<br>신청기간 : 12월<br>신청방법 : 031-000-0000</td></tr></table>";
        index.saveBody(new AnsanBody(Board.WWW13, "124", Instant.now(), table));
        var candidates = index.search("", null, 1, 10, true);
        assertThat(candidates.results()).singleElement().satisfies(item -> {
            assertThat(item.evidence()).contains("안산 시민", "12월").doesNotContain("031");
            assertThat(item.candidate()).isTrue();
            assertThat(item.conditions()).singleElement().satisfies(c -> assertThat(c.expression()).isEqualTo("만 65세 이상"));
        });
        index.replace(new Snapshot(Board.B0517, Instant.now(), 1, List.of(newer)));
        index.saveBody(new AnsanBody(Board.B0517, "124", Instant.now(), table));
        assertThat(index.search("", null, 1, 10, true).total()).isOne();
        assertThat(index.search("", Board.B0517, 1, 10, true).total()).isOne();
        index.replace(new Snapshot(Board.B0517, Instant.now(), 1, List.of(older)));
        index.replace(new Snapshot(Board.WWW13, Instant.now(), 1, List.of(new Entry("124", day, "변경된 제목"))));
        assertThat(index.search("", null, 1, 10, true).total()).isZero();
    }

    @Test void rejectsClosuresAndInstitutionRecruitment() {
        for (String title : List.of("청년 수당 지원 중단", "바우처 사업자 모집", "일자리 수행기관 모집", "통합돌봄 제공기관 공개모집", "청년 지원 기업 모집")) {
            var body = new AnsanBody(Board.B0214, "1", Instant.now(), "<table><tr><th>제목</th><td>"
                    + title + "</td></tr><tr><th>내용</th><td>신청 방법 안내</td></tr></table>");
            assertThat(body.analyze().candidate()).isFalse();
        }
    }
}
