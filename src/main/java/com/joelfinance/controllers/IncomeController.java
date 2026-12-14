package com.joelfinance.controllers;

import com.joelfinance.dto.ApiResponse;
import com.joelfinance.dto.Contracts.IncomeBundle;
import com.joelfinance.dto.Contracts.IncomeCreateRequest;
import com.joelfinance.dto.Contracts.IncomeSourceView;
import com.joelfinance.dto.Contracts.LedgerRow;
import com.joelfinance.dto.Contracts.ScheduleUpdate;
import com.joelfinance.dto.Contracts.TransactionUpdate;
import com.joelfinance.security.CurrentUser;
import com.joelfinance.services.IncomeService;
import com.joelfinance.utilities.DateRanges;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/income")
public class IncomeController {
    private final IncomeService incomeService;
    private final CurrentUser currentUser;

    public IncomeController(IncomeService incomeService, CurrentUser currentUser) {
        this.incomeService = incomeService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public ApiResponse<IncomeBundle> list(
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        var range = DateRanges.resolve(preset, from, to);
        return ApiResponse.ok(incomeService.list(currentUser.require(), range.from(), range.to()));
    }

    @PostMapping
    public ApiResponse<IncomeSourceView> create(@Valid @RequestBody IncomeCreateRequest request) {
        return ApiResponse.ok("Income schedule created", incomeService.create(currentUser.require(), request));
    }

    @GetMapping("/schedules")
    public ApiResponse<IncomeBundle> schedules(
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return list(preset, from, to);
    }

    @PostMapping("/schedules")
    public ApiResponse<IncomeSourceView> createSchedule(@Valid @RequestBody IncomeCreateRequest request) {
        return create(request);
    }

    @PutMapping("/{id}")
    public ApiResponse<IncomeSourceView> update(@PathVariable UUID id, @RequestBody ScheduleUpdate request) {
        return ApiResponse.ok("Income updated", incomeService.updateSchedule(currentUser.require(), id, request));
    }

    @PutMapping("/schedules/{id}")
    public ApiResponse<IncomeSourceView> updateSchedule(@PathVariable UUID id, @RequestBody ScheduleUpdate request) {
        return update(id, request);
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable UUID id) {
        incomeService.deleteSource(currentUser.require(), id);
        return ApiResponse.ok("Income schedule stopped", null);
    }

    @PutMapping("/transactions/{id}")
    public ApiResponse<LedgerRow> updateTransaction(@PathVariable UUID id, @Valid @RequestBody TransactionUpdate request) {
        return ApiResponse.ok("Income occurrence updated", incomeService.updateTransaction(currentUser.require(), id, request));
    }

    @PostMapping("/transactions/{id}/confirm")
    public ApiResponse<LedgerRow> confirm(@PathVariable UUID id) {
        return ApiResponse.ok("Income marked as received", incomeService.confirm(currentUser.require(), id));
    }

    @DeleteMapping("/transactions/{id}")
    public ApiResponse<Void> skip(@PathVariable UUID id) {
        incomeService.skip(currentUser.require(), id);
        return ApiResponse.ok("Income occurrence removed", null);
    }
}
