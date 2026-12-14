package com.daelim.supportfit.program;

import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.assertThat;

class AnsanDocumentsTests {
    @Test void recognizesIndividualTrainingAndTuitionButSkipsClosedAndRecruitingNotices() {
        for (String title : java.util.List.of("대학생 등록금 반값 지원", "평생교육이용권", "농어민 기회소득", "AI 부트캠프")) {
            assertThat(analyze(title).candidate()).as(title).isTrue();
        }
        assertThat(analyze("취업교육 강사 모집").candidate()).isFalse();
        assertThat(analyze("등록금 신청 종료").candidate()).isFalse();
        assertThat(analyze("동계 청년 행정체험연수 선발결과 공고").candidate()).isFalse();
        assertThat(analyze("농어민 기회소득").evidence()).startsWith("신청기간").doesNotContain("신청장소");
    }

    private AnsanBody.Analysis analyze(String title) {
        return new AnsanBody(AnsanNoticeIndex.Board.B0214, "1", java.time.Instant.now(),
                "<table><tr><th>제목</th><td>" + title + "</td></tr><tr><th>내용</th><td>"
                + "▢ 신청기간 : 2026. 10. 12. ~ 10. 30. ▢ 신청장소 주민센터</td></tr></table>").analyze();
    }

    @Test void keepsApplicationDatesEvenAfterALongIntroduction() {
        var body = new AnsanBody(AnsanNoticeIndex.Board.B0214, "1", java.time.Instant.now(),
                "<table><tr><th>제목</th><td>청년 참여자 모집</td></tr><tr><th>내용</th><td>"
                + "긴 소개".repeat(70) + " ○ 근무기간 : 2027년 1월 ○ 접수기간 : 2026. 11. 18.(수) 10:00 ~ 11. 26.(목) 18:00"
                + " ○ 신청자격 : 안산시 거주</td></tr></table>");
        assertThat(body.analyze().evidence()).startsWith("접수기간").contains("11. 26.(목) 18:00").doesNotContain("근무기간");
    }

    @Test void keepsConditionalWordingAndOmitsContacts() {
        assertThat(AnsanDocuments.extract("""
                ○ 제출서류
                ①참여신청서(기관 배부), ②주민등록등본, ③장애증빙서류(해당자에 한함)
                ○ 문의처 : 031-123-4567
                """)).containsExactly("참여신청서(기관 배부)", "주민등록등본", "장애증빙서류(해당자에 한함)");
        assertThat(AnsanDocuments.extract("5. 제출서류 : 공고문 제출서류 참조")).isEmpty();
        assertThat(AnsanDocuments.extract("신청서류 : 확인서 문의 010-0000-0000")).isEmpty();
    }

    @Test void keepsEachNumberedLineTogether() {
        assertThat(AnsanDocuments.extract("""
                ▣ 제출서류
                1. 보증료 지원 신청서, 서약서
                2. 임대차계약서, 부동산 등기사항 전부증명서
                ▣ 문의
                """)).containsExactly("보증료 지원 신청서, 서약서", "임대차계약서, 부동산 등기사항 전부증명서");
    }
}
