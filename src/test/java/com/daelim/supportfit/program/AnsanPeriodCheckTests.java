package com.daelim.supportfit.program;

import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties="supportfit.ansan.initial-delay=PT24H")
@Transactional
class AnsanPeriodCheckTests {
    @Autowired AnsanPeriodCheck check;
    @Autowired OfficialNoticeController notices;
    private OfficialNoticeCatalog.Notice rentNotice() {
        return notices.notices().stream().filter(n -> n.category().equals("HOUSING")).findFirst().orElseThrow();
    }

    @Test
    void onlyMatchingNoticeAndDatesAdvanceThePeriodCheck() {
        String html = """
            <table><tr><th>고시공고번호</th><td>안산시 공고 제2026-709호</td></tr>
            <tr><th>내용</th><td>○&nbsp;신청기간 : 2026. 3. 30. ~ 2026. 5. 29.<br>○ 지원대상</td></tr></table>
            """;
        var manual = rentNotice().verifiedAt();
        assertThat(check.recordMatch(Jsoup.parse(html))).isTrue();
        var verified = rentNotice();
        assertThat(verified.title()).contains("청년월세");
        assertThat(verified.periodCheckedAt()).isNotNull();
        assertThat(verified.verifiedAt()).isEqualTo(manual);
        assertThat(check.recordMatch(Jsoup.parse(html.replace("5. 29.", "6. 1.")))).isFalse();
        var changed = rentNotice();
        assertThat(changed.periodCheckResult()).isEqualTo("CHANGED");
        assertThat(changed.status()).isEqualTo("접수 상태 확인 필요");
        assertThat(changed.end()).isEqualTo(verified.end());
        assertThat(check.recordMatch(Jsoup.parse(html.replace("709호", "710호")))).isFalse();
        assertThat(check.recordMatch(Jsoup.parse("<p>점검 중</p>"))).isFalse();
        assertThat(rentNotice().periodCheckResult()).isEqualTo("UNREADABLE");
        check.recordFailure("UNAVAILABLE");
        var unavailable = rentNotice();
        assertThat(unavailable.periodCheckResult()).isEqualTo("UNAVAILABLE");
        assertThat(unavailable.periodCheckedAt()).isEqualTo(verified.periodCheckedAt());
        assertThat(unavailable.periodAttemptedAt()).isNotNull();
        assertThat(check.recordMatch(Jsoup.parse(html))).isTrue();
        assertThat(rentNotice().periodCheckResult()).isEqualTo("MATCHED");
    }
}
