package com.daelim.supportfit.program;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.regex.Pattern;
import org.jsoup.Jsoup;
import tools.jackson.databind.json.JsonMapper;

public final class AnsanAttachmentCollector {
    private static final URI DOWNLOAD = URI.create("https://www.ansan.go.kr/common/file/FileDown.do");
    private static final Pattern ID = Pattern.compile("fnFileDownLoad\\('([A-Za-z0-9]{15,80})'\\)");
    private static final int LIMIT = 5_000_000;

    static String fileId(AnsanBody source, String format) {
        var analysis = source.analyze();
        if (!analysis.candidate() || source.attachmentExcerpt() != null) return null;
        var page = Jsoup.parse(source.html());
        if (page.text().replaceAll("\\s+", "").matches(".*(신청|접수|모집)기간.*")) return null;
        var files = page.select("a.p-attach__link").stream()
                .filter(a -> a.text().matches("(?is).*공고.*\\.(hwpx|pdf)\\b.*"))
                .filter(a -> !a.text().contains("신청서")).toList();
        if (files.size() != 1 || !files.get(0).text().toLowerCase(java.util.Locale.ROOT).contains("." + format)) return null;
        var id = ID.matcher(files.get(0).attr("onclick"));
        return id.find() ? id.group(1) : null;
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 1 || !args[0].matches("pdf|hwpx")) throw new IllegalArgumentException("pdf or hwpx");
        String format = args[0];
        var json = JsonMapper.builder().build();
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        try (var files = Files.newDirectoryStream(Path.of(".supportfit/ansan/body"), "*.json")) {
            for (var file : files) {
                var source = json.readValue(Files.readAllBytes(file), AnsanBody.class);
                String id = fileId(source, format);
                if (id == null) continue;
                Thread.sleep(900);
                var request = HttpRequest.newBuilder(DOWNLOAD).timeout(Duration.ofSeconds(25))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .header("User-Agent", "SupportFit/0.1")
                        .POST(HttpRequest.BodyPublishers.ofString("file_id=" + id)).build();
                var response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
                try (var input = response.body()) {
                    if (response.statusCode() != 200) throw new java.io.IOException("HTTP " + response.statusCode());
                    byte[] bytes = input.readNBytes(LIMIT + 1);
                    if (bytes.length > LIMIT) continue;
                    String excerpt;
                    try {
                        excerpt = format.equals("pdf") ? PdfExcerpt.extract(bytes) : HwpxExcerpt.extract(bytes);
                    } catch (java.io.IOException invalid) {
                        System.err.println(file.getFileName() + " 첨부파일 분석 실패");
                        continue;
                    }
                    if (excerpt.isBlank()) continue;
                    var updated = new AnsanBody(source.board(), source.number(), source.checkedAt(), source.html(), excerpt);
                    var temp = file.resolveSibling(file.getFileName() + "." + format + ".tmp");
                    json.writeValue(temp.toFile(), updated);
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    System.out.println(file.getFileName() + " " + format + " 반영");
                }
            }
        }
    }
}
