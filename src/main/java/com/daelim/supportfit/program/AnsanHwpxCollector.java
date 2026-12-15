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

public final class AnsanHwpxCollector {
    private static final URI DOWNLOAD = URI.create("https://www.ansan.go.kr/common/file/FileDown.do");
    private static final Pattern ID = Pattern.compile("fnFileDownLoad\\('([A-Za-z0-9]{15,80})'\\)");
    private static final int LIMIT = 5_000_000;

    static String fileId(AnsanBody source) {
        var analysis = source.analyze();
        if (!analysis.candidate() || source.attachmentExcerpt() != null) return null;
        var page = Jsoup.parse(source.html());
        if (page.text().replaceAll("\\s+", "").matches(".*(신청|접수|모집)기간.*")) return null;
        var files = page.select("a.p-attach__link").stream()
                .filter(a -> a.text().matches("(?is).*공고.*\\.hwpx.*"))
                .filter(a -> !a.text().contains("신청서")).toList();
        if (files.size() != 1) return null;
        var id = ID.matcher(files.get(0).attr("onclick"));
        return id.find() ? id.group(1) : null;
    }

    public static void main(String[] args) throws Exception {
        var json = JsonMapper.builder().build();
        var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        try (var files = Files.newDirectoryStream(Path.of(".supportfit/ansan/body"), "*.json")) {
            for (var file : files) {
                var source = json.readValue(Files.readAllBytes(file), AnsanBody.class);
                String id = fileId(source);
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
                    String excerpt = HwpxExcerpt.extract(bytes);
                    if (excerpt.isBlank()) continue;
                    var updated = new AnsanBody(source.board(), source.number(), source.checkedAt(), source.html(), excerpt);
                    var temp = file.resolveSibling(file.getFileName() + ".hwpx.tmp");
                    json.writeValue(temp.toFile(), updated);
                    Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    System.out.println(file.getFileName() + " HWPX 반영");
                }
            }
        }
    }
}
