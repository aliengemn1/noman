package com.library.export.controller;

import com.library.export.model.ExportJob;
import com.library.export.service.ExportService;
import com.library.export.service.JobRegistry;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Job API:
 *   POST /api/export            -> start a job, returns { jobId }
 *   GET  /api/export/{id}/status-> { status, rowsWritten, ... } (Vue polls this)
 *   GET  /api/export/{id}/file  -> streams the finished CSV for download
 */
@RestController
@RequestMapping("/api/export")
public class ExportController {

    private final JobRegistry registry;
    private final ExportService exportService;

    public ExportController(JobRegistry registry, ExportService exportService) {
        this.registry = registry;
        this.exportService = exportService;
    }

    @PostMapping
    public ResponseEntity<Map<String, String>> start(
            @RequestParam(name = "delimiter", required = false, defaultValue = "comma") String delimiter,
            @RequestParam(name = "format", required = false, defaultValue = "csv") String format) {
        ExportJob job = registry.create();
        // returns immediately; runs on worker pool
        exportService.runExport(job,
                ExportService.Delimiter.from(delimiter),
                ExportService.Format.from(format));
        return ResponseEntity.accepted().body(Map.of("jobId", job.getId()));
    }

    @GetMapping("/{id}/status")
    public ResponseEntity<Map<String, Object>> status(@PathVariable String id) {
        ExportJob job = registry.get(id);
        if (job == null) {
            return ResponseEntity.notFound().build();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("jobId", job.getId());
        body.put("status", job.getStatus().name());
        body.put("rowsWritten", job.getRowsWritten());
        body.put("ready", job.getStatus() == ExportJob.Status.DONE);
        if (job.getStatus() == ExportJob.Status.FAILED) {
            // Generic message only -- never leak raw JDBC/Oracle errors (they
            // expose schema, SQL, paths). The full detail is in the server log.
            body.put("error", "Export failed. Please contact the administrator.");
        }
        return ResponseEntity.ok(body);
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<FileSystemResource> download(@PathVariable String id) {
        ExportJob job = registry.get(id);
        if (job == null || job.getStatus() != ExportJob.Status.DONE || job.getFilePath() == null) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
        Path path = Paths.get(job.getFilePath());
        if (!Files.exists(path)) {
            return ResponseEntity.notFound().build();
        }
        String downloadName = job.getFileName() != null ? job.getFileName() : "export.csv";
        // Pick the right content type so browsers/Excel handle it correctly.
        String contentType = downloadName.endsWith(".xlsx")
                ? "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                : "text/csv; charset=UTF-8";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + downloadName + "\"")
                .contentType(MediaType.parseMediaType(contentType))
                .body(new FileSystemResource(path));
    }
}
