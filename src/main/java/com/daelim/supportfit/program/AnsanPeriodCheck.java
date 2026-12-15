package com.daelim.supportfit.program;

import java.io.IOException;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class AnsanPeriodCheck {
    static final String URL = "https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code=WWW13&bbs_seq=1667910";
    private static final Logger log = LoggerFactory.getLogger(AnsanPeriodCheck.class);
    private static final String DATE = "(\\d{4})\\.\\s*(\\d{1,2})\\.\\s*(\\d{1,2})\\.?";
    private static final Pattern PERIOD = Pattern.compile("신청기간\\s*:\\s*" + DATE + "\\s*~\\s*" + DATE + "(?=\\s|$)");
    private final JdbcTemplate jdbc;

    AnsanPeriodCheck(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Scheduled(initialDelayString="${supportfit.ansan.initial-delay:PT1M}", fixedDelayString="PT24H")
    public void verify() {
        try {
            var page = Jsoup.connect(URL).userAgent("SupportFit/0.1").timeout(12000)
                    .maxBodySize(2_000_000).followRedirects(false).get();
            if (!recordMatch(page)) log.warn("안산시 공고 신청 기간 재확인 필요 (1667910)");
        } catch (IOException exception) {
            recordFailure("UNAVAILABLE");
            log.warn("안산시 공고 재확인 실패 (1667910): {}", exception.getClass().getSimpleName());
        }
    }

    boolean recordMatch(Document page) {
        for (var table : page.select("table")) {
            if (!"안산시 공고 제2026-709호".equals(cell(table, "고시공고번호"))) continue;
            var match = PERIOD.matcher(cell(table, "내용"));
            if (!match.find()) break;
            try {
                var start = LocalDate.of(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)), Integer.parseInt(match.group(3)));
                var end = LocalDate.of(Integer.parseInt(match.group(4)), Integer.parseInt(match.group(5)), Integer.parseInt(match.group(6)));
                if (match.find() || end.isBefore(start)) break;
                int matched = jdbc.update("""
                        update program_version set period_checked_at=current_timestamp,
                            period_attempted_at=current_timestamp,period_check_result='MATCHED'
                        where official_url=? and start_date=? and end_date=? and verification_status='REVIEWED'
                        and id in (select p.current_version_id from program p join data_source s on s.id=p.source_id
                                   where s.enabled and p.external_id='WWW13/1667910')
                        """, URL, start, end);
                if (matched == 1) return true;
                recordFailure("CHANGED");
                return false;
            } catch (DateTimeException invalidDate) {
                break;
            }
        }
        recordFailure("UNREADABLE");
        return false;
    }

    void recordFailure(String result) {
        jdbc.update("""
                update program_version set period_check_result=?,period_attempted_at=current_timestamp
                where official_url=? and verification_status='REVIEWED'
                and id in (select p.current_version_id from program p join data_source s on s.id=p.source_id
                           where s.enabled and p.external_id='WWW13/1667910')
                """, result, URL);
    }

    private static String cell(org.jsoup.nodes.Element table, String label) {
        for (var heading : table.select("tr > th")) {
            var value = heading.nextElementSibling();
            if (label.equals(heading.text()) && value != null && value.tagName().equals("td")) return value.text();
        }
        return "";
    }
}
