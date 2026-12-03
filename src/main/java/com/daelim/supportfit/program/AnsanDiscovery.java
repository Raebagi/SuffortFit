package com.daelim.supportfit.program;

import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class AnsanDiscovery {
    static final String LIST = "https://www.ansan.go.kr/www/common/bbs/selectPageListBbs.do?bbs_code=WWW13";
    private static final Pattern DETAIL = Pattern.compile("fnGoDetail\\(\\s*(\\d{1,12})\\s*\\)\\s*;\\s*return false;?");
    record Candidate(String number, String title) {
        String url() {
            return "https://www.ansan.go.kr/www/common/bbs/selectBbsDetail.do?bbs_code=WWW13&bbs_seq=" + number;
        }
    }
    private final DiscoveryRepository repository;
    AnsanDiscovery(DiscoveryRepository repository) { this.repository = repository; }

    @Scheduled(initialDelayString="${supportfit.discovery.initial-delay:PT2M}", fixedDelayString="PT24H")
    public void discover() {
        if (!repository.enabled()) return;
        var run = UUID.randomUUID();
        var started = Instant.now();
        try {
            var page = Jsoup.connect(LIST).data("sch_type","sj","sch_text","지원")
                    .userAgent("SupportFit/0.1").timeout(12000).maxBodySize(2_000_000).followRedirects(false).get();
            var candidates = parse(page);
            if (candidates.isEmpty()) repository.record(run, started, "FAILED", 0, "NO_RECOGNIZED_ROWS");
            else repository.save(run, candidates, started);
        } catch (IOException unavailable) {
            repository.record(run, started, "FAILED", 0, "UNAVAILABLE");
        }
    }

    static List<Candidate> parse(Document page) {
        var found = new LinkedHashMap<String, Candidate>();
        for (var link : page.select("table td a[onclick]")) {
            var match = DETAIL.matcher(link.attr("onclick").trim());
            if (!match.matches() || link.text().isBlank()) continue;
            String number = match.group(1);
            found.putIfAbsent(number, new Candidate(number, link.text()));
        }
        return List.copyOf(found.values());
    }
}
