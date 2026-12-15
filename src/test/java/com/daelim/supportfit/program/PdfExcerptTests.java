package com.daelim.supportfit.program;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class PdfExcerptTests {
    private static final String MAIN = "1. 모집일정 : 2026. 9. 7.(월) 10:00 ~ 9. 11.(금) 18:00";

    @Test void separatesWaitingFromRegularAndExcludesCourseDates() {
        String result = PdfExcerpt.fromText(MAIN + "\n" + """
                ※ 미달 및 대기 접수 : 2026. 9. 14.(월) 10:00 ~ 9. 16.(수) 18:00
                2. 교육기간 : 2026. 9. 28.(월) ~ 2026. 11. 19.(목)
                3. 교육대상 : 18세 이상 안산시민
                """);
        assertThat(result).contains("[PDF] 모집기간", "[PDF] 미달 및 대기 접수기간", "[PDF] 지원대상 : 18세 이상 안산시민")
                .doesNotContain("11. 19.");
    }

    @Test void ambiguousDatesAndBareTargetsAreNotEnough() {
        assertThat(PdfExcerpt.fromText(MAIN + "\n" + MAIN.replace("11.", "12."))).isEmpty();
        assertThat(PdfExcerpt.fromText(MAIN + " 변경 예정")).isEmpty();
        assertThat(PdfExcerpt.fromText("교육대상 : 청년")).isEmpty();
    }

    @Test void blankPdfProducesNoClaim() throws IOException {
        try (var pdf = new PDDocument(); var bytes = new ByteArrayOutputStream()) {
            pdf.addPage(new PDPage());
            pdf.save(bytes);
            assertThat(PdfExcerpt.extract(bytes.toByteArray())).isEmpty();
        }
    }

    @Test void onlyOneOfficialAttachmentIsEligible() {
        String html = "<table><tr><th>제목</th><td>수강생 모집</td></tr><tr><th>내용</th><td>수강생을 모집합니다.</td></tr></table>";
        String file = "<a class=\"p-attach__link\" onclick=\"fnFileDownLoad('123456789012345')\">공고문.pdf</a>";
        var board = AnsanNoticeIndex.Board.WWW13;
        var single = new AnsanBody(board, "1", Instant.EPOCH, html + file);
        assertThat(AnsanAttachmentCollector.fileId(single, "pdf")).isEqualTo("123456789012345");
        assertThat(AnsanAttachmentCollector.fileId(single, "hwpx")).isNull();
        var multiple = new AnsanBody(board, "1", Instant.EPOCH, html + file + file.replace("pdf", "hwpx"));
        assertThat(AnsanAttachmentCollector.fileId(multiple, "pdf")).isNull();
    }
}
