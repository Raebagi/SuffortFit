package com.daelim.supportfit.program;

import java.time.Instant;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;

record AnsanBody(AnsanNoticeIndex.Board board, String number, Instant checkedAt, String html, String attachmentExcerpt) {
    AnsanBody(AnsanNoticeIndex.Board board, String number, Instant checkedAt, String html) {
        this(board, number, checkedAt, html, null);
    }
    private static final Pattern EXCLUDED = Pattern.compile(
            "접수마감|지원중단|사업자모집|참여약국|수탁|수행기관|제공기관|위원.{0,4}모집|기업모집|토론회|지급일자변경|공동주택소방|아이돌봄사|용역|단체모집|법인모집|공시송달|행정예고|채용|선정결과|입찰|공모전|워크숍|설명회");
    private static final Pattern BENEFIT = Pattern.compile(
            "보증료지원|지원금|수당|장학|바우처|주택|입주자|월세|대여|감면|일자리|교육생|훈련생|수강생|청년|돌봄|의료비|교통비|생활비|보조금|급여|정착지원|복지|생계비|임대료");
    private static final Pattern ADDITIONAL_BENEFIT = Pattern.compile("등록금|교육이용권|기회소득|취업교육|직업훈련|부트캠프");
    private static final Pattern APPLICATION = Pattern.compile("신청|접수|지원대상|참여자모집|입주자모집|수강생을?모집");
    private static final Pattern LABEL = Pattern.compile(
            "지원대상|신청대상|모집대상|참여대상|신청자격|입주자격|지원내용|사업대상|참여자격|신청기간|접수기간|모집기간|신청방법|접수방법");

    record Analysis(String title, boolean candidate, String evidence, java.util.List<AnsanEligibility.Condition> conditions,
                    java.util.List<String> documents) {}

    Analysis analyze() {
        Document document = Jsoup.parse(html);
        String title = cell(document, "제목").text();
        var content = cell(document, "내용");
        if (title.isBlank()) throw new IllegalArgumentException("Empty title");
        String body = content.wholeText().replace('\u00a0', ' ');
        String compact = body.replaceAll("\\s+", "");
        String subject = title.replaceAll("\\s+", "");
        boolean candidate = !EXCLUDED.matcher(subject).find() && !subject.matches(".*(사업종료|신청종료|접수종료|선발결과|합격자|강사모집|입법예고).*")
                && (BENEFIT.matcher(subject).find() || ADDITIONAL_BENEFIT.matcher(subject).find())
                && APPLICATION.matcher(compact).find();
        if (candidate && attachmentExcerpt != null && !compact.matches(".*(신청|접수|모집)기간.*")) {
            body += "\n" + attachmentExcerpt;
        }
        String evidence = body.replaceAll("[○●▶▣□▢❍]", "\n")
                .replaceAll("(?m)(신청기간|신청방법|접수기간|접수방법|모집기간)\\s*\\R+\\s*[-:]?\\s*", "$1 : ").lines().map(String::strip)
                .filter(line -> LABEL.matcher(line.replaceAll("\\s+", "")).find())
                .filter(line -> !line.matches(".*(?:@|\\d{2,3}[- ]?\\d{3,4}[- ]?\\d{4}).*"))
                .map(line -> line.length() > 160 ? line.substring(0, 160) + "…" : line)
                .distinct()
                .sorted(java.util.Comparator.comparingInt(line -> line.replace(" ", "").matches(".*(신청|접수|모집)기간.*") ? 0 : 1))
                .limit(5).collect(java.util.stream.Collectors.joining("\n"));
        return new Analysis(title, candidate, evidence, candidate ? AnsanEligibility.extract(body) : java.util.List.of(),
                candidate ? AnsanDocuments.extract(body) : java.util.List.of());
    }

    private static org.jsoup.nodes.Element cell(Document document, String label) {
        return document.select("th").stream().filter(th -> th.text().equals(label))
                .map(org.jsoup.nodes.Element::nextElementSibling)
                .filter(td -> td != null && td.is("td")).findFirst().orElseThrow();
    }
}
