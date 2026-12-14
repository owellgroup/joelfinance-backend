package com.joelfinance.controllers;

import com.joelfinance.dto.ApiResponse;
import com.joelfinance.dto.Contracts.AllocationRequest;
import com.joelfinance.dto.Contracts.BudgetRow;
import com.joelfinance.dto.Contracts.BudgetUpsert;
import com.joelfinance.dto.Contracts.ContributionRequest;
import com.joelfinance.dto.Contracts.GoalRequest;
import com.joelfinance.dto.Contracts.GoalView;
import com.joelfinance.dto.Contracts.PocketView;
import com.joelfinance.dto.Contracts.SpendRequest;
import com.joelfinance.security.CurrentUser;
import com.joelfinance.services.BudgetService;
import com.joelfinance.services.PocketMoneyService;
import com.joelfinance.services.SavingsService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

@RestController
public class PocketSavingsBudgetController {
    private final PocketMoneyService pocketMoneyService;
    private final SavingsService savingsService;
    private final BudgetService budgetService;
    private final CurrentUser currentUser;

    public PocketSavingsBudgetController(PocketMoneyService pocketMoneyService, SavingsService savingsService, BudgetService budgetService, CurrentUser currentUser) {
        this.pocketMoneyService = pocketMoneyService;
        this.savingsService = savingsService;
        this.budgetService = budgetService;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/pocket-money")
    public ApiResponse<PocketView> pocket(@RequestParam(required = false) Integer year, @RequestParam(required = false) Integer month) {
        YearMonth period = year == null || month == null ? YearMonth.now() : YearMonth.of(year, month);
        return ApiResponse.ok(pocketMoneyService.overview(currentUser.require(), period.getYear(), period.getMonthValue()));
    }

    @PostMapping("/api/pocket-money/allocations")
    public ApiResponse<PocketView> allocate(@Valid @RequestBody AllocationRequest request) {
        return ApiResponse.ok("Pocket money updated", pocketMoneyService.allocate(currentUser.require(), request));
    }

    @PostMapping("/api/pocket-money/transactions")
    public ApiResponse<PocketView> spend(@Valid @RequestBody SpendRequest request) {
        return ApiResponse.ok("Pocket spending recorded", pocketMoneyService.spend(currentUser.require(), request));
    }

    @DeleteMapping("/api/pocket-money/transactions/{id}")
    public ApiResponse<Void> deleteSpend(@PathVariable UUID id) {
        pocketMoneyService.deleteSpend(currentUser.require(), id);
        return ApiResponse.ok("Pocket spending removed", null);
    }

    @GetMapping("/api/savings")
    public ApiResponse<List<GoalView>> savings() {
        return ApiResponse.ok(savingsService.list(currentUser.require()));
    }

    @PostMapping("/api/savings/goals")
    public ApiResponse<GoalView> createGoal(@Valid @RequestBody GoalRequest request) {
        return ApiResponse.ok("Savings goal created", savingsService.create(currentUser.require(), request));
    }

    @PutMapping("/api/savings/goals/{id}")
    public ApiResponse<GoalView> updateGoal(@PathVariable UUID id, @Valid @RequestBody GoalRequest request) {
        return ApiResponse.ok("Savings goal updated", savingsService.update(currentUser.require(), id, request));
    }

    @DeleteMapping("/api/savings/goals/{id}")
    public ApiResponse<Void> deleteGoal(@PathVariable UUID id) {
        savingsService.delete(currentUser.require(), id);
        return ApiResponse.ok("Savings goal removed", null);
    }

    @PostMapping("/api/savings/contributions")
    public ApiResponse<GoalView> contribute(@Valid @RequestBody ContributionRequest request) {
        return ApiResponse.ok("Contribution recorded", savingsService.contribute(currentUser.require(), request));
    }

    @PostMapping("/api/savings/contributions/{id}/confirm")
    public ApiResponse<GoalView> confirm(@PathVariable UUID id) {
        return ApiResponse.ok("Transfer confirmed", savingsService.confirm(currentUser.require(), id));
    }

    @DeleteMapping("/api/savings/contributions/{id}")
    public ApiResponse<Void> deleteContribution(@PathVariable UUID id) {
        savingsService.deleteContribution(currentUser.require(), id);
        return ApiResponse.ok("Contribution removed", null);
    }

    @GetMapping("/api/budgets")
    public ApiResponse<List<BudgetRow>> budgets(@RequestParam(required = false) Integer year, @RequestParam(required = false) Integer month) {
        YearMonth period = year == null || month == null ? YearMonth.now() : YearMonth.of(year, month);
        return ApiResponse.ok(budgetService.list(currentUser.require(), period.getYear(), period.getMonthValue()));
    }

    @PostMapping("/api/budgets")
    public ApiResponse<BudgetRow> upsertBudget(@Valid @RequestBody BudgetUpsert request) {
        return ApiResponse.ok("Budget saved", budgetService.upsert(currentUser.require(), request));
    }

    @DeleteMapping("/api/budgets/{id}")
    public ApiResponse<Void> deleteBudget(@PathVariable UUID id) {
        budgetService.delete(currentUser.require(), id);
        return ApiResponse.ok("Budget removed", null);
    }
}
