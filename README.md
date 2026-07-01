# MARC21 / SirsiDynix catalog export (Java + Spring Boot)

Streams 200k+ bibliographic records out of Oracle 11g into a UTF-8 **CSV with
BOM** that opens correctly in Excel (Arabic/diacritics intact). The file is
built **on the server** as a background job; Vue only starts it, polls, and
downloads.

## Why the old export failed (and why this one doesn't)

| Problem before | Fix here |
|---|---|
| Built the file in the browser / single request → Apache & browser timeouts | Async **background job**; the start request returns a `jobId` instantly |
| Loaded all rows into memory → OOM at scale | Forward-only **server-side cursor** + `setFetchSize` array fetch; rows are flushed per chunk, memory stays flat |
| `.xls` 65,536-row cap | CSV (no row cap) UTF-8 + BOM |
| Inconsistent chunked reads | Deterministic `ORDER BY bib_id` on the indexed PK |

## Run

```bash
export DB_HOST=192.168.100.150
export DB_PORT=1521
export DB_SID=ORCL
export DB_USER=sirsi
export DB_PASS=********           # the secret — keep it out of source control
export EXPORT_DIR=/var/lib/marc-export

gradle bootRun
```

## Credentials — where they go / changing the password

- **Never hardcoded.** Read from env vars `DB_HOST / DB_PORT / DB_SID / DB_USER /
  DB_PASS` (see `src/main/resources/application.yml`).
- In production put them in a systemd `EnvironmentFile`, a `.env` excluded from
  git, or a secrets manager.
- **To change the password:** update `DB_PASS` and restart the service. No code
  change.

## API (consumed by `frontend/ExportButton.vue`)

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/export` | start job → `{ "jobId": "..." }` |
| GET | `/api/export/{id}/status` | `{ status, rowsWritten, ready }` (poll this) |
| GET | `/api/export/{id}/file` | download finished CSV |

## The export query

See `ExportService.EXPORT_SQL`. Deterministic `ORDER BY c.bib_id` on the indexed
primary key keeps chunked fetching consistent and lets Oracle stream without a
huge sort. **Map the `catalog` table/column names to your actual Symphony
schema.**

## Apache

`apache/marc-export.conf` — serves the Vue `dist/`, proxies `/api/*` to the
backend, and raises `Timeout` / `ProxyTimeout` to 1800s for large downloads.

## Tuning

- `export.fetch-size` (default 5000) — rows per Oracle round trip.
- Worker pool size in `config/AsyncConfig.java`.
- Single-node job tracking is in-memory (`JobRegistry`). For a cluster, back it
  with a DB/Redis and put `EXPORT_DIR` on shared storage.
