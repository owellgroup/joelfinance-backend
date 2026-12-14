package com.joelfinance.controllers;

import com.joelfinance.dto.ApiResponse;
import com.joelfinance.dto.Contracts.FinanceOverview;
import com.joelfinance.dto.Contracts.LedgerPage;
import com.joelfinance.dto.Contracts.MonthlySummary;
import com.joelfinance.dto.Contracts.ProfileView;
import com.joelfinance.dto.Contracts.SetupRequest;
import com.joelfinance.security.CurrentUser;
import com.joelfinance.services.FinanceCalculationService;
import com.joelfinance.services.PersonalFinanceService;
import com.joelfinance.utilities.DateRanges;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/finance")
public class FinanceController {
    private final PersonalFinanceService personalFinanceService;
    private final FinanceCalculationService calculationService;
    private final CurrentUser currentUser;

    public FinanceController(PersonalFinanceService personalFinanceService, FinanceCalculationService calculationService, CurrentUser currentUser) {
        this.personalFinanceService = personalFinanceService;
        this.calculationService = calculationService;
        this.currentUser = currentUser;
    }

    @GetMapping("/profile")
    public ApiResponse<ProfileView> profile() {
        return ApiResponse.ok(personalFinanceService.profile(currentUser.require()));
    }

    @PostMapping("/setup")
    public ApiResponse<ProfileView> setup(@Valid @RequestBody SetupRequest request) {
        return ApiResponse.ok("Personal finance setup saved", personalFinanceService.setup(currentUser.require(), request));
    }

    @GetMapping("/overview")
    public ApiResponse<FinanceOverview> overview(
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return ApiResponse.ok(personalFinanceService.overview(currentUser.require(), preset, from, to));
    }

    @GetMapping("/monthly-summary")
    public ApiResponse<MonthlySummary> summary(@RequestParam(required = false) Integer year, @RequestParam(required = false) Integer month) {
        return ApiResponse.ok(personalFinanceService.monthly(currentUser.require(), year, month));
    }

    @GetMapping("/transactions")
    public ApiResponse<LedgerPage> transactions(
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String kind,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(defaultValue = "date") String sort,
            @RequestParam(defaultValue = "asc") String direction
    ) {
        return ApiResponse.ok(calculationService.ledger(currentUser.require(), DateRanges.resolve(preset, from, to), q, category, status, kind, page, size, sort, direction));
    }
}
