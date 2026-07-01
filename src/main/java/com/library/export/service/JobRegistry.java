package com.library.export.service;

import com.library.export.model.ExportJob;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks jobs in memory. Fine for a single-node deployment. For a clustered
 * setup, back this with a shared store (DB row / Redis) so any node can answer
 * status and serve the file from shared storage.
 *
 * Jobs are evicted after EVICT_AFTER so the map cannot grow without bound
 * (an unauthenticated flood of /api/export calls would otherwise leak memory).
 */
@Component
public class JobRegistry {

    private static final Duration EVICT_AFTER = Duration.ofHours(6);

    private final ConcurrentHashMap<String, ExportJob> jobs = new ConcurrentHashMap<>();

    public ExportJob create() {
        String id = UUID.randomUUID().toString();
        ExportJob job = new ExportJob(id);
        jobs.put(id, job);
        return job;
    }

    public ExportJob get(String id) {
        return jobs.get(id);
    }

    /** Drop old job records hourly. The CSV files themselves are swept by
     *  FileCleanupJob; this just keeps the in-memory map from growing. */
    @Scheduled(fixedRate = 3_600_000L)
    public void evictOld() {
        Instant cutoff = Instant.now().minus(EVICT_AFTER);
        jobs.values().removeIf(j -> j.getCreatedAt().isBefore(cutoff));
    }
}
