package com.joelfinance.controllers;

import com.joelfinance.dto.ApiResponse;
import com.joelfinance.dto.Contracts.ReportTable;
import com.joelfinance.security.CurrentUser;
import com.joelfinance.services.ExportService;
import com.joelfinance.services.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final ReportService reportService;
    private final ExportService exportService;
    private final CurrentUser currentUser;

    public ReportController(ReportService reportService, ExportService exportService, CurrentUser currentUser) {
        this.reportService = reportService;
        this.exportService = exportService;
        this.currentUser = currentUser;
    }

    @GetMapping("/personal-finance")
    public ApiResponse<ReportTable> personal(
            @RequestParam(required = false) String report,
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return ApiResponse.ok(reportService.personal(currentUser.require(), report, preset, from, to));
    }

    @GetMapping("/forex")
    public ApiResponse<ReportTable> forex(
            @RequestParam(required = false) String report,
            @RequestParam(required = false) UUID accountId,
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return ApiResponse.ok(reportService.forex(currentUser.require(), report, accountId, preset, from, to));
    }

    @GetMapping("/export")
    public ResponseEntity<byte[]> export(
            @RequestParam String module,
            @RequestParam(required = false) String report,
            @RequestParam(defaultValue = "csv") String format,
            @RequestParam(required = false) UUID accountId,
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        var user = currentUser.require();
        ReportTable table = "forex".equalsIgnoreCase(module)
                ? reportService.forex(user, report, accountId, preset, from, to)
                : reportService.personal(user, report, preset, from, to);
        var file = exportService.export(table, format);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.filename() + "\"")
                .contentType(file.mediaType())
                .body(file.bytes());
    }
}
