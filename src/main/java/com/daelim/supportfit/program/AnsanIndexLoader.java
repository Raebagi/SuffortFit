package com.daelim.supportfit.program;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
class AnsanIndexLoader implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(AnsanIndexLoader.class);
    private final java.util.Map<Path, Long> imported = new java.util.HashMap<>();
    private final ObjectMapper json;
    private final AnsanNoticeIndex index;
    private final Path directory;
    private final EnumMap<AnsanNoticeIndex.Board, Long> modified = new EnumMap<>(AnsanNoticeIndex.Board.class);

    AnsanIndexLoader(ObjectMapper json, AnsanNoticeIndex index,
                     @Value("${supportfit.ansan.directory:.supportfit/ansan}") Path directory) {
        this.json = json;
        this.index = index;
        this.directory = directory;
    }

    @Override
    public void run(ApplicationArguments args) { refresh(); }

    @Scheduled(initialDelayString = "PT1M", fixedDelayString = "PT1M")
    public synchronized void refresh() {
        for (var board : AnsanNoticeIndex.Board.values()) {
            Path file = directory.resolve(board.name() + ".json");
            if (!Files.isRegularFile(file)) continue;
            try {
                long timestamp = Files.getLastModifiedTime(file).toMillis();
                if (modified.getOrDefault(board, -1L) == timestamp) continue;
                var snapshot = json.readValue(Files.readAllBytes(file), AnsanNoticeIndex.Snapshot.class);
                if (snapshot.board() != board) throw new IllegalArgumentException("Wrong board");
                index.replace(snapshot);
                modified.put(board, timestamp);
                log.info("Loaded {} notices from {}", snapshot.total(), board);
            } catch (IOException | RuntimeException error) {
                log.warn("Could not import {}. Retaining the previous index. {}", board, error.getClass().getSimpleName());
            }
        }
        Path bodies = directory.resolve("body");
        if (!Files.isDirectory(bodies)) return;
        try (var files = Files.newDirectoryStream(bodies, "*.json")) {
            for (Path file : files) importBody(file);
        } catch (IOException error) {
            log.warn("Could not list Ansan bodies", error);
        }
    }

    private void importBody(Path file) {
        try {
            long timestamp = Files.getLastModifiedTime(file).toMillis();
            if (imported.getOrDefault(file, -1L) == timestamp) return;
            var body = json.readValue(Files.readAllBytes(file), AnsanBody.class);
            if (!file.getFileName().toString().equals(body.board() + "-" + body.number() + ".json")) {
                throw new IllegalArgumentException("Mismatched source");
            }
            index.saveBody(body);
            imported.put(file, timestamp);
        } catch (IOException | RuntimeException error) {
            log.warn("Could not read {} ({})", file.getFileName(), error.getClass().getSimpleName());
        }
    }
}
