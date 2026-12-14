package com.joelfinance.controllers;

import com.joelfinance.dto.ApiResponse;
import com.joelfinance.dto.Contracts.CategoryRequest;
import com.joelfinance.dto.Contracts.CategoryView;
import com.joelfinance.dto.Contracts.ExpenseBundle;
import com.joelfinance.dto.Contracts.ExpenseCreateRequest;
import com.joelfinance.dto.Contracts.ExpenseUpdate;
import com.joelfinance.dto.Contracts.ExpenseView;
import com.joelfinance.dto.Contracts.LedgerRow;
import com.joelfinance.dto.Contracts.PayRequest;
import com.joelfinance.dto.Contracts.ScheduleUpdate;
import com.joelfinance.security.CurrentUser;
import com.joelfinance.services.ExpenseService;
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
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/expenses")
public class ExpenseController {
    private final ExpenseService expenseService;
    private final CurrentUser currentUser;

    public ExpenseController(ExpenseService expenseService, CurrentUser currentUser) {
        this.expenseService = expenseService;
        this.currentUser = currentUser;
    }

    @GetMapping
    public ApiResponse<ExpenseBundle> list(
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        var range = DateRanges.resolve(preset, from, to);
        return ApiResponse.ok(expenseService.list(currentUser.require(), range.from(), range.to()));
    }

    @PostMapping
    public ApiResponse<ExpenseView> create(@Valid @RequestBody ExpenseCreateRequest request) {
        return ApiResponse.ok("Expense saved", expenseService.create(currentUser.require(), request));
    }

    @PutMapping("/{id}")
    public ApiResponse<ExpenseView> update(@PathVariable UUID id, @RequestBody ScheduleUpdate request) {
        return ApiResponse.ok("Expense updated", expenseService.updateSchedule(currentUser.require(), id, request));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable UUID id) {
        expenseService.deleteExpense(currentUser.require(), id);
        return ApiResponse.ok("Expense stopped", null);
    }

    @GetMapping("/categories")
    public ApiResponse<List<CategoryView>> categories() {
        return ApiResponse.ok(expenseService.categories(currentUser.require()));
    }

    @PostMapping("/categories")
    public ApiResponse<CategoryView> createCategory(@Valid @RequestBody CategoryRequest request) {
        return ApiResponse.ok("Category created", expenseService.createCategory(currentUser.require(), request));
    }

    @PutMapping("/categories/{id}")
    public ApiResponse<CategoryView> updateCategory(@PathVariable UUID id, @Valid @RequestBody CategoryRequest request) {
        return ApiResponse.ok("Category updated", expenseService.updateCategory(currentUser.require(), id, request));
    }

    @DeleteMapping("/categories/{id}")
    public ApiResponse<Void> deleteCategory(@PathVariable UUID id) {
        expenseService.deleteCategory(currentUser.require(), id);
        return ApiResponse.ok("Category removed", null);
    }

    @GetMapping("/schedules")
    public ApiResponse<ExpenseBundle> schedules(
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return list(preset, from, to);
    }

    @PostMapping("/schedules")
    public ApiResponse<ExpenseView> createSchedule(@Valid @RequestBody ExpenseCreateRequest request) {
        return create(request);
    }

    @PutMapping("/transactions/{id}")
    public ApiResponse<LedgerRow> updateTransaction(@PathVariable UUID id, @Valid @RequestBody ExpenseUpdate request) {
        return ApiResponse.ok("Expense occurrence updated", expenseService.updateTransaction(currentUser.require(), id, request));
    }

    @PostMapping("/transactions/{id}/pay")
    public ApiResponse<LedgerRow> pay(@PathVariable UUID id, @RequestBody(required = false) PayRequest request) {
        return ApiResponse.ok("Expense marked as paid", expenseService.pay(currentUser.require(), id, request));
    }

    @DeleteMapping("/transactions/{id}")
    public ApiResponse<Void> skip(@PathVariable UUID id) {
        expenseService.skip(currentUser.require(), id);
        return ApiResponse.ok("Expense occurrence removed", null);
    }
}
