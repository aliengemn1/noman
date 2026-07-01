package com.library.export.controller;

import com.library.export.service.DashboardService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Read-only dashboard API consumed by the static dashboard page.
 *   GET /api/dashboard/summary
 *   GET /api/dashboard/months
 *   GET /api/dashboard/over-time?granularity=day|week|month&month=YYYY-MM
 *   GET /api/dashboard/dewey
 */
@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboard;

    public DashboardController(DashboardService dashboard) {
        this.dashboard = dashboard;
    }

    @GetMapping("/summary")
    public Map<String, Object> summary() {
        return dashboard.summary();
    }

    @GetMapping("/months")
    public List<String> months() {
        return dashboard.availableMonths();
    }

    @GetMapping("/over-time")
    public List<Map<String, Object>> overTime(
            @RequestParam(defaultValue = "month") String granularity,
            @RequestParam(required = false) String month) {
        return dashboard.recordsOverTime(granularity, month);
    }

    @GetMapping("/dewey")
    public List<Map<String, Object>> dewey() {
        return dashboard.deweyDistribution();
    }
}
