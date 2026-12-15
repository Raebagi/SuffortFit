package com.daelim.supportfit.program;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class HwpxExcerptTests {
    private static final String PERIOD = "○ 신청기간 : 2026. 9. 14.(월) 10:00 ~ 9. 28.(월) 18:00";

    @Test void ignoresTablesContactsAndSecondaryDeadlines() throws IOException {
        String result = HwpxExcerpt.extract(zip(p(PERIOD + "(15일간) &lt;10월 7일 발표예정&gt;") + p(PERIOD)
                + p("신청기간 : 선정일로부터 14일 이내") + p("지원대상 : 안산시 거주")
                + "<hp:tbl>" + p("신청대상 : 65세 이상") + "</hp:tbl>" + p("신청대상 : 031-123-4567")));
        assertThat(result).isEqualTo("[HWPX] " + PERIOD.substring(2) + "\n[HWPX] 지원대상 : 안산시 거주");
    }

    @Test void skipsConflictsAndOversizedArchives() throws IOException {
        assertThat(HwpxExcerpt.extract(zip(p(PERIOD) + p(PERIOD.replace("28.", "29."))))).isEmpty();
        assertThatThrownBy(() -> HwpxExcerpt.extract(zip("x".repeat(4_000_001)))).isInstanceOf(IOException.class);
    }

    @Test void prefersOriginalPeriod() {
        String html = "<table><tr><th>제목</th><td>교육이용권</td></tr><tr><th>내용</th><td>신청기간 : 변경 예정</td></tr></table>";
        var source = new AnsanBody(AnsanNoticeIndex.Board.WWW13, "1", java.time.Instant.now(), html, PERIOD);
        assertThat(source.analyze().evidence()).isEqualTo("신청기간 : 변경 예정");
    }

    private String p(String text) {
        return "<hp:p><hp:run><hp:t>" + text + "</hp:t></hp:run></hp:p>";
    }

    private byte[] zip(String body) throws IOException {
        var buffer = new ByteArrayOutputStream();
        try (var out = new ZipOutputStream(buffer)) {
            out.putNextEntry(new ZipEntry("Contents/section0.xml"));
            out.write(("<section>" + body + "</section>").getBytes(StandardCharsets.UTF_8));
        }
        return buffer.toByteArray();
    }
}
