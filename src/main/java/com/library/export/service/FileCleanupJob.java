package com.library.export.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.util.stream.Stream;

/**
 * Finished export files pile up on disk. This sweeps the output directory
 * hourly and deletes CSVs older than export.retention-hours (default 24h).
 * Without this, a daily 200k-row export would slowly fill the volume.
 */
@Component
public class FileCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(FileCleanupJob.class);

    private final Path outputDir;
    private final Duration retention;

    public FileCleanupJob(@Value("${export.output-dir}") String outputDir,
                          @Value("${export.retention-hours:24}") long retentionHours) {
        this.outputDir = Paths.get(outputDir);
        this.retention = Duration.ofHours(retentionHours);
    }

    // Every hour, on the hour. fixedRate is in ms.
    @Scheduled(fixedRateString = "${export.cleanup-interval-ms:3600000}")
    public void sweep() {
        if (!Files.isDirectory(outputDir)) return;
        Instant cutoff = Instant.now().minus(retention);
        int deleted = 0;
        try (Stream<Path> files = Files.list(outputDir)) {
            for (Path p : (Iterable<Path>) files::iterator) {
                // Only our own export files (csv / txt / tsv / xlsx), never anything else in the dir.
                String n = p.getFileName().toString();
                if (!n.startsWith("catalog_export_")
                        || !(n.endsWith(".csv") || n.endsWith(".txt") || n.endsWith(".tsv") || n.endsWith(".xlsx"))) continue;
                try {
                    Instant modified = Files.getLastModifiedTime(p).toInstant();
                    if (modified.isBefore(cutoff)) {
                        Files.delete(p);
                        deleted++;
                    }
                } catch (IOException e) {
                    log.warn("Could not inspect/delete {}: {}", p, e.getMessage());
                }
            }
        } catch (IOException e) {
            log.warn("Cleanup sweep failed: {}", e.getMessage());
        }
        if (deleted > 0) log.info("Cleanup removed {} old export file(s)", deleted);
    }
}
