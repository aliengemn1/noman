package com.library.export.service;

import com.library.export.model.ExportJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.BufferedWriter;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;

/**
 * Streams catalog records out of Oracle and writes a UTF-8 (with BOM) CSV on
 * the server. Memory stays flat regardless of row count because we:
 *   - keep the JDBC connection in a forward-only, read-only cursor,
 *   - set a fetch size so the driver array-fetches N rows per round trip,
 *   - write+flush each row and never accumulate the result set in memory.
 */
@Service
public class ExportService {

    private static final Logger log = LoggerFactory.getLogger(ExportService.class);

    // UTF-8 BOM. Excel needs this to detect UTF-8 and render Arabic/diacritics.
    private static final byte[] UTF8_BOM = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};

    /**
     * REAL SirsiDynix Symphony (Unicorn) schema, verified against the live DB
     * (Oracle 11g 11.2.0.4, SID "unic", schema SIRSI):
     *
     *   CATALOG  -- one row per bib record. PK = CATALOG_KEY (indexed).
     *               Column MARC is the FK that links to the MARC field rows.
     *   MARC0    -- the MARC21 fields, ONE ROW PER TAG (3.7M rows).
     *               Joined via MARC0.MARC = CATALOG.MARC.
     *               TAG_NUMBER = MARC field; TAG = the field text (UTF-8 Arabic).
     *
     * MARC0 has many rows per bib, so we pivot the key fields with correlated
     * subqueries, each taking the FIRST occurrence (lowest TAG_POSITION):
     *   245 = title   100 = main author   020 (=20) = ISBN
     *   260 = publication (|b publisher |c year)
     * The CALL NUMBER comes from the CALLNUM table (ITEM_NUMBER, first
     * CALL_SEQUENCE) joined on CATALOG_KEY -- that is the real shelf call
     * number, not the MARC 082 Dewey field.
     * YEAR_OF_PUB is a clean numeric column on CATALOG, so we use it directly.
     *
     * Determinism + streaming: ORDER BY c.catalog_key (the PK, already indexed)
     * keeps chunked fetching consistent and lets Oracle stream without a huge
     * sort. NOTE: 11g -- no FETCH FIRST / OFFSET; use ROWNUM if you ever cap.
     */
    private static final String EXPORT_SQL = """
            SELECT  c.catalog_key   AS catalog_key,
                    c.flexible_key  AS flexible_key,
                    (SELECT m.tag FROM marc0 m
                       WHERE m.marc = c.marc AND m.tag_number = 245
                         AND m.tag_position = (SELECT MIN(m2.tag_position) FROM marc0 m2
                                               WHERE m2.marc = c.marc AND m2.tag_number = 245)) AS title,
                    (SELECT m.tag FROM marc0 m
                       WHERE m.marc = c.marc AND m.tag_number = 100
                         AND m.tag_position = (SELECT MIN(m2.tag_position) FROM marc0 m2
                                               WHERE m2.marc = c.marc AND m2.tag_number = 100)) AS author,
                    (SELECT m.tag FROM marc0 m
                       WHERE m.marc = c.marc AND m.tag_number = 20
                         AND m.tag_position = (SELECT MIN(m2.tag_position) FROM marc0 m2
                                               WHERE m2.marc = c.marc AND m2.tag_number = 20)) AS isbn,
                    c.year_of_pub   AS year_of_pub,
                    (SELECT m.tag FROM marc0 m
                       WHERE m.marc = c.marc AND m.tag_number = 260
                         AND m.tag_position = (SELECT MIN(m2.tag_position) FROM marc0 m2
                                               WHERE m2.marc = c.marc AND m2.tag_number = 260)) AS publication,
                    (SELECT cn.item_number FROM callnum cn
                       WHERE cn.catalog_key = c.catalog_key
                         AND cn.call_sequence = (SELECT MIN(cn2.call_sequence) FROM callnum cn2
                                                 WHERE cn2.catalog_key = c.catalog_key)) AS call_number,
                    c.date_created  AS date_created
            FROM    catalog c
            ORDER BY c.catalog_key
            """;

    private final DataSource dataSource;
    private final int fetchSize;
    private final Path outputDir;

    public ExportService(DataSource dataSource,
                         @Value("${export.fetch-size:5000}") int fetchSize,
                         @Value("${export.output-dir}") String outputDir) {
        this.dataSource = dataSource;
        this.fetchSize = fetchSize;
        this.outputDir = Paths.get(outputDir);
    }

    /**
     * Runs on a background worker thread (see AsyncConfig). The HTTP request
     * that triggered it has already returned a job ID, so there is no browser
     * or Apache timeout pressure here.
     */
    /** Field delimiter the user can pick. The char is what separates columns. */
    public enum Delimiter {
        COMMA(',', "csv"),
        PIPE('|', "txt"),
        TAB('\t', "tsv");

        final char ch;
        final String ext;
        Delimiter(char ch, String ext) { this.ch = ch; this.ext = ext; }

        public static Delimiter from(String name) {
            if (name == null) return COMMA;
            return switch (name.trim().toLowerCase()) {
                case "pipe", "|" -> PIPE;
                case "tab", "\\t", "tsv" -> TAB;
                default -> COMMA;
            };
        }
    }

    /** Output format the user can pick. */
    public enum Format {
        CSV("csv"), XLSX("xlsx");
        final String ext;
        Format(String ext) { this.ext = ext; }
        public static Format from(String name) {
            return (name != null && name.trim().equalsIgnoreCase("xlsx")) ? XLSX : CSV;
        }
    }

    @Async("exportExecutor")
    public void runExport(ExportJob job, Delimiter delimiter, Format format) {
        job.setStatus(ExportJob.Status.RUNNING);
        String ext = format == Format.XLSX ? "xlsx" : delimiter.ext;
        String fileName = "catalog_export_" + job.getId() + "." + ext;
        Path target = outputDir.resolve(fileName);

        try {
            Files.createDirectories(outputDir);

            try (Connection conn = dataSource.getConnection();
                 // Read-only, forward-only cursor -> server-side streaming.
                 PreparedStatement ps = conn.prepareStatement(
                         EXPORT_SQL,
                         ResultSet.TYPE_FORWARD_ONLY,
                         ResultSet.CONCUR_READ_ONLY)) {

                conn.setAutoCommit(false);     // required for cursor streaming on some drivers
                ps.setFetchSize(fetchSize);    // array fetch N rows per round trip

                long rows = (format == Format.XLSX)
                        ? writeXlsx(target, ps, job)
                        : writeBomThenStream(target, ps, job, delimiter);
                job.setRowsWritten(rows);
            }

            job.setFileName("catalog_export." + ext);
            job.setFilePath(target.toString());
            job.setStatus(ExportJob.Status.DONE);
            log.info("Export {} finished: {} rows ({} {}) -> {}",
                    job.getId(), job.getRowsWritten(), format, delimiter, target);

        } catch (Exception e) {
            // Don't leave a half-written file behind for a failed job.
            try { Files.deleteIfExists(target); } catch (Exception ignore) { }
            job.setError(e.getMessage());
            job.setStatus(ExportJob.Status.FAILED);
            log.error("Export {} failed", job.getId(), e);
        }
    }

    /**
     * True .xlsx via Apache POI SXSSF (streaming). Keeps only a small window of
     * rows in memory (100), flushing the rest to a temp file, so 253k+ rows
     * stay flat. Arabic renders natively in Excel (no BOM needed for xlsx).
     */
    private long writeXlsx(Path target, PreparedStatement ps, ExportJob job) throws Exception {
        // SXSSFWorkbook(100) = sliding window of 100 rows kept in RAM.
        try (org.apache.poi.xssf.streaming.SXSSFWorkbook wb =
                     new org.apache.poi.xssf.streaming.SXSSFWorkbook(100);
             var os = Files.newOutputStream(target)) {
            wb.setCompressTempFiles(true);
            org.apache.poi.ss.usermodel.Sheet sheet = wb.createSheet("Catalog");

            long count = 0;
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                int cols = meta.getColumnCount();

                // Bold header row.
                org.apache.poi.ss.usermodel.Font bold = wb.createFont();
                bold.setBold(true);
                org.apache.poi.ss.usermodel.CellStyle headStyle = wb.createCellStyle();
                headStyle.setFont(bold);

                org.apache.poi.ss.usermodel.Row header = sheet.createRow(0);
                for (int i = 1; i <= cols; i++) {
                    org.apache.poi.ss.usermodel.Cell c = header.createCell(i - 1);
                    c.setCellValue(meta.getColumnLabel(i));
                    c.setCellStyle(headStyle);
                }

                int rowIdx = 1;
                while (rs.next()) {
                    org.apache.poi.ss.usermodel.Row row = sheet.createRow(rowIdx++);
                    for (int i = 1; i <= cols; i++) {
                        String v = cleanMarc(rs.getString(i));
                        row.createCell(i - 1).setCellValue(v == null ? "" : v);
                    }
                    if (++count % fetchSize == 0) {
                        job.setRowsWritten(count);   // progress for the poller
                    }
                }
            }
            wb.write(os);
            wb.dispose();   // remove POI temp files
            return count;
        }
    }

    /**
     * Single pass: write BOM, header, then stream every row flushing per chunk.
     * Kept in one method so the BOM and the data share one output stream.
     */
    private long writeBomThenStream(Path target, PreparedStatement ps, ExportJob job,
                                    Delimiter delimiter) throws Exception {
        char sep = delimiter.ch;
        try (var os = Files.newOutputStream(target)) {
            os.write(UTF8_BOM);
            Writer w = new BufferedWriter(new OutputStreamWriter(os, StandardCharsets.UTF_8), 1 << 16);

            long count = 0;
            try (ResultSet rs = ps.executeQuery()) {
                ResultSetMetaData meta = rs.getMetaData();
                int cols = meta.getColumnCount();

                // Header row.
                StringBuilder header = new StringBuilder();
                for (int i = 1; i <= cols; i++) {
                    if (i > 1) header.append(sep);
                    header.append(field(meta.getColumnLabel(i), sep));
                }
                w.write(header.toString());
                w.write("\r\n");   // CRLF: Excel-friendly line endings

                StringBuilder row = new StringBuilder(256);
                while (rs.next()) {
                    row.setLength(0);
                    for (int i = 1; i <= cols; i++) {
                        if (i > 1) row.append(sep);
                        row.append(field(cleanMarc(rs.getString(i)), sep));
                    }
                    row.append("\r\n");
                    w.write(row.toString());

                    if (++count % fetchSize == 0) {
                        w.flush();                 // release the chunk to disk
                        job.setRowsWritten(count); // progress for the poller
                    }
                }
            }
            w.flush();
            return count;
        }
    }

    // Precompiled once (cleanMarc runs ~millions of times -- never compile per call).
    private static final java.util.regex.Pattern SUBFIELD_MARKER =
            java.util.regex.Pattern.compile("\\|[a-z0-9]");
    // Symphony control sequences that are not subfields: authority links ("|=^A154114")
    // and the "|?UNAUTHORIZED" flag. Removed entirely, not turned into a space.
    private static final java.util.regex.Pattern CONTROL_MARKER =
            java.util.regex.Pattern.compile("\\|[=?]\\S*");
    private static final java.util.regex.Pattern MULTI_SPACE =
            java.util.regex.Pattern.compile("\\s+");

    /**
     * MARC0 stores subfields inline with a "|x" delimiter (Symphony uses the
     * pipe as the subfield marker), e.g. "بيروت:|bدار الفكر|c2000". For a
     * human-readable export we drop the "|<letter>" markers and join subfields
     * with a space. Null-safe; non-MARC columns pass through unchanged.
     */
    private static String cleanMarc(String value) {
        if (value == null || value.indexOf('|') < 0) return value;
        String s = CONTROL_MARKER.matcher(value).replaceAll("");
        s = SUBFIELD_MARKER.matcher(s).replaceAll(" ");
        s = MULTI_SPACE.matcher(s).replaceAll(" ").trim();
        // A stray leading pipe (e.g. "|ايام لبنانيه") is not a subfield marker.
        while (s.startsWith("|")) s = s.substring(1).trim();
        return s;
    }

    /**
     * RFC-4180 field escaping for the chosen delimiter, plus a guard against
     * CSV/formula injection: a cell beginning with = + - @ (or tab/CR) is
     * prefixed with a single quote so Excel treats it as text, not a formula.
     * The value is quoted if it contains the active delimiter, a quote, or a
     * line break -- so switching to pipe/tab stays correct even when a title
     * happens to contain that character.
     */
    private static String field(String value, char delimiter) {
        if (value == null || value.isEmpty()) return "";
        String v = value;
        char c0 = v.charAt(0);
        if (c0 == '=' || c0 == '+' || c0 == '-' || c0 == '@' || c0 == '\t' || c0 == '\r') {
            v = "'" + v;
        }
        boolean needsQuote = v.indexOf(delimiter) >= 0
                || v.indexOf('"') >= 0
                || v.indexOf('\n') >= 0
                || v.indexOf('\r') >= 0;
        if (!needsQuote) return v;
        return '"' + v.replace("\"", "\"\"") + '"';
    }
}
