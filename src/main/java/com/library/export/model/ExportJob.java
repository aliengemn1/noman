package com.library.export.model;

import java.time.Instant;

/**
 * State of a single export job. Mutated by the worker thread, read by the
 * status endpoint -- fields are volatile so the polling thread sees updates.
 */
public class ExportJob {

    public enum Status { PENDING, RUNNING, DONE, FAILED }

    private final String id;
    private final Instant createdAt = Instant.now();

    private volatile Status status = Status.PENDING;
    private volatile long rowsWritten = 0;
    private volatile String filePath;     // server-side path, never exposed to the browser
    private volatile String fileName;     // suggested download name
    private volatile String error;

    public ExportJob(String id) {
        this.id = id;
    }

    public String getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }

    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public long getRowsWritten() { return rowsWritten; }
    public void setRowsWritten(long rowsWritten) { this.rowsWritten = rowsWritten; }

    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }

    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }

    public String getError() { return error; }
    public void setError(String error) { this.error = error; }
}
