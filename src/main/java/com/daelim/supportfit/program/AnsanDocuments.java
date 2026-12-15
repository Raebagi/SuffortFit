package com.daelim.supportfit.program;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.regex.Pattern;

/** Keeps the city's wording, including qualifiers such as "해당자에 한함". */
final class AnsanDocuments {
    private static final Pattern HEADER = Pattern.compile(
            "(?m)(?:^|[○●▶▣□❍※])\\s*(?:\\d+[.)]\\s*)?(?:제출|신청|구비|준비)\\s*서류\\s*[:：]?\\s*");
    private static final Pattern END = Pattern.compile(
            "[○●▶▣□❍]|(?:^|\\s)(?:붙임|첨부파일|문\\s*의\\s*처|문의\\s*[:：]|접수기간|신청방법|선정방법|유의사항)");
    private static final Pattern ITEM = Pattern.compile("(?m)(?:^\\s*\\d{1,2}[.)]\\s+|[①-⑳])");
    private static final Pattern DOCUMENT = Pattern.compile(
            "신청서|동의서|증명|증빙|서약서|확인서|계약서|등본|초본|결과지|사본|자격증|신분증|증서|계획서|소개서|통장|진단서|조사서|이력서|결과서");
    private static final Pattern PRIVATE = Pattern.compile("@|(?:\\d[ ().-]*){9,}|https?://");

    private AnsanDocuments() {}

    static List<String> extract(String body) {
        var header = HEADER.matcher(body);
        if (!header.find()) return List.of();
        String section = body.substring(header.end());
        var end = END.matcher(section);
        if (end.find()) section = section.substring(0, end.start());
        var documents = new LinkedHashSet<String>();
        for (String part : ITEM.split(section)) {
            String item = part.strip().replaceAll("\\s+", " ").replaceFirst("[,，]$", "");
            if (item.length() > 260 || PRIVATE.matcher(item).find() || !DOCUMENT.matcher(item).find()) continue;
            if (item.contains("공고문 참조") || item.contains("첨부 참조")) continue;
            documents.add(item);
            if (documents.size() == 15) break;
        }
        return List.copyOf(documents);
    }
}
