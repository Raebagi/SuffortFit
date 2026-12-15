package com.daelim.supportfit.program;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;
import org.jsoup.Jsoup;
import org.jsoup.parser.Parser;

final class HwpxExcerpt {
    private static final int MAX_XML = 4_000_000;
    private static final Pattern LABEL = Pattern.compile(
            "^[\\s○●□▢▶❍\\d.)-]*(신청기간|접수기간|모집기간|지원대상|신청대상)\\s*[:：]\\s*(.+)$");
    private static final Pattern CONTACT = Pattern.compile("@|\\d{2,3}[- ]?\\d{3,4}[- ]?\\d{4}");

    static String extract(byte[] bytes) throws IOException {
        var periods = new LinkedHashSet<String>();
        var targets = new LinkedHashSet<String>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            int remaining = MAX_XML;
            for (int count = 0; count < 200; count++) {
                var entry = zip.getNextEntry();
                if (entry == null) break;
                byte[] data = zip.readNBytes(remaining + 1);
                remaining -= data.length;
                if (remaining < 0) throw new IOException("HWPX exceeds extraction limit");
                if (!entry.getName().equals("Contents/section0.xml")) continue;
                var xml = Jsoup.parse(new String(data, StandardCharsets.UTF_8), "", Parser.xmlParser());
                for (var paragraph : xml.getElementsByTag("hp:p")) {
                    if (paragraph.parents().stream().anyMatch(p -> p.tagName().equals("hp:tbl"))
                            || !paragraph.getElementsByTag("hp:tbl").isEmpty()) continue;
                    StringBuilder line = new StringBuilder();
                    paragraph.getElementsByTag("hp:t").forEach(t -> line.append(t.wholeText()));
                    String text = line.toString().replace('\u00a0', ' ').replaceAll("\\s+", " ").strip();
                    var match = LABEL.matcher(text);
                    if (!match.matches() || text.length() > 145 || CONTACT.matcher(text).find()) continue;
                    String value = "[HWPX] " + match.group(1) + " : " + match.group(2);
                    if (match.group(1).endsWith("기간")) {
                        if (match.group(2).matches("20\\d{2}\\.\\s*\\d{1,2}\\..*[~∼～].*\\d{1,2}\\.\\s*\\d{1,2}.*")) {
                            periods.add(value.replaceFirst("\\s*\\(\\d+일간\\)\\s*<[^>]*발표예정>$", ""));
                        }
                    } else targets.add(value);
                }
                break;
            }
        }
        if (periods.size() != 1) return "";
        String period = periods.iterator().next();
        return targets.size() == 1 ? period + "\n" + targets.iterator().next() : period;
    }
}
