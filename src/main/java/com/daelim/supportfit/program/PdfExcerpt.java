package com.daelim.supportfit.program;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.regex.Pattern;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;

final class PdfExcerpt {
    private static final Pattern FIELD = Pattern.compile(
            "^[\\s○●□▢▶❍※\\d.)-]*(신청기간|접수기간|모집기간|모집일정|미달 및 대기 접수|교육대상|지원대상|신청대상)\\s*[:：]\\s*(.+)$");
    private static final String DATE = "\\d{1,2}\\.\\s*\\d{1,2}\\.?\\s*(?:\\([월화수목금토일]\\))?\\s*(?:\\d{1,2}:\\d{2})?";
    private static final Pattern RANGE = Pattern.compile(
            "20\\d{2}\\.\\s*" + DATE + "\\s*[~∼～]\\s*(?:20\\d{2}\\.\\s*)?" + DATE);

    static String extract(byte[] bytes) throws IOException {
        try (var document = Loader.loadPDF(bytes)) {
            if (document.isEncrypted() || document.getNumberOfPages() > 20) return "";
            return fromText(new PDFTextStripper().getText(document));
        }
    }

    static String fromText(String text) {
        var periods = new LinkedHashSet<String>();
        var waiting = new LinkedHashSet<String>();
        var targets = new LinkedHashSet<String>();
        for (String raw : text.lines().toList()) {
            String line = raw.replace('\u00a0', ' ').replaceAll("\\s+", " ").strip();
            var match = FIELD.matcher(line);
            if (!match.matches()) continue;
            String label = match.group(1);
            String value = match.group(2);
            if (label.endsWith("대상")) {
                if (value.length() <= 120 && !value.matches(".*(@|\\d{2,3}[- ]?\\d{3,4}[- ]?\\d{4}).*")) {
                    targets.add("[PDF] " + label.replace("교육대상", "지원대상") + " : " + value);
                }
            } else {
                if (!RANGE.matcher(value).matches()) return "";
                if (label.equals("미달 및 대기 접수")) waiting.add("[PDF] 미달 및 대기 접수기간 : " + value);
                else periods.add("[PDF] " + label.replace("모집일정", "모집기간") + " : " + value);
            }
        }
        if (periods.size() != 1 || waiting.size() > 1) return "";
        periods.addAll(waiting);
        if (targets.size() == 1) periods.addAll(targets);
        return String.join("\n", periods);
    }
}
