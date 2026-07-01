package com.library.export.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read-only analytics for the cataloging dashboard. All queries hit CATALOG /
 * MARC0 with GROUP BY and are 11g-safe (no FETCH FIRST). DATE_CREATED drives
 * the time series; tag 082 drives the Dewey distribution.
 */
@Service
public class DashboardService {

    private final JdbcTemplate jdbc;

    public DashboardService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Records cataloged per bucket (DAY | WEEK | MONTH). Optionally filtered to
     * a single month (YYYY-MM) -- handy for the "pick a month" drill-down.
     * Returns ordered { label -> count } pairs.
     */
    public List<Map<String, Object>> recordsOverTime(String granularity, String month) {
        // Oracle TO_CHAR format per bucket. WEEK uses ISO year+week (IYYY-IW).
        String fmt = switch (granularity == null ? "month" : granularity.toLowerCase()) {
            case "day"   -> "YYYY-MM-DD";
            case "week"  -> "IYYY\"-W\"IW";
            default      -> "YYYY-MM";
        };

        StringBuilder sql = new StringBuilder(
                "SELECT TO_CHAR(date_created, '" + fmt + "') AS bucket, COUNT(*) AS n " +
                "FROM catalog WHERE date_created IS NOT NULL ");
        List<Object> params = new ArrayList<>();
        if (month != null && !month.isBlank()) {
            // Restrict to the chosen YYYY-MM.
            sql.append("AND TO_CHAR(date_created, 'YYYY-MM') = ? ");
            params.add(month.trim());
        }
        sql.append("GROUP BY TO_CHAR(date_created, '").append(fmt).append("') ")
           .append("ORDER BY bucket");

        return jdbc.query(sql.toString(), (rs, i) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("label", rs.getString("bucket"));
            row.put("count", rs.getLong("n"));
            return row;
        }, params.toArray());
    }

    /**
     * Records per Dewey class (000-900) from MARC tag 082. We bucket on the
     * first digit of the (trimmed) call number and only count rows that start
     * with a digit, so non-numeric / blank 082s are ignored.
     */
    public List<Map<String, Object>> deweyDistribution() {
        String sql =
                "SELECT SUBSTR(TRIM(tag), 1, 1) AS cls, COUNT(*) AS n " +
                "FROM marc0 " +
                "WHERE tag_number = 82 AND REGEXP_LIKE(TRIM(tag), '^[0-9]') " +
                "GROUP BY SUBSTR(TRIM(tag), 1, 1) " +
                "ORDER BY cls";

        // Arabic Dewey class names.
        Map<String, String> names = Map.of(
                "0", "000 المعارف العامة", "1", "100 الفلسفة وعلم النفس",
                "2", "200 الديانات", "3", "300 العلوم الاجتماعية",
                "4", "400 اللغات", "5", "500 العلوم البحتة",
                "6", "600 العلوم التطبيقية", "7", "700 الفنون",
                "8", "800 الآداب", "9", "900 التاريخ والجغرافيا");

        return jdbc.query(sql, (rs, i) -> {
            String cls = rs.getString("cls");
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("class", cls + "xx");
            row.put("label", names.getOrDefault(cls, cls + "xx"));
            row.put("count", rs.getLong("n"));
            return row;
        });
    }

    /** Headline totals for the dashboard cards. */
    public Map<String, Object> summary() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totalRecords", jdbc.queryForObject("SELECT COUNT(*) FROM catalog", Long.class));
        out.put("totalCatalogers",
                jdbc.queryForObject("SELECT COUNT(DISTINCT create_name) FROM catalog", Long.class));
        // This month's new records.
        out.put("thisMonth", jdbc.queryForObject(
                "SELECT COUNT(*) FROM catalog WHERE TO_CHAR(date_created,'YYYY-MM') = TO_CHAR(SYSDATE,'YYYY-MM')",
                Long.class));
        return out;
    }

    /** Distinct months present in the data (YYYY-MM), newest first -- for the picker. */
    public List<String> availableMonths() {
        return jdbc.queryForList(
                "SELECT DISTINCT TO_CHAR(date_created,'YYYY-MM') ym FROM catalog " +
                "WHERE date_created IS NOT NULL ORDER BY ym DESC",
                String.class);
    }
}
