package com.joelfinance.controllers;

import com.joelfinance.dto.ApiResponse;
import com.joelfinance.dto.Contracts.AllocationRequestForex;
import com.joelfinance.dto.Contracts.AllocationView;
import com.joelfinance.dto.Contracts.ForexAccountRequest;
import com.joelfinance.dto.Contracts.ForexAccountView;
import com.joelfinance.dto.Contracts.ForexOverview;
import com.joelfinance.dto.Contracts.ForexTxnRequest;
import com.joelfinance.dto.Contracts.ForexTxnView;
import com.joelfinance.dto.Contracts.JournalRequest;
import com.joelfinance.dto.Contracts.JournalView;
import com.joelfinance.dto.Contracts.MilestoneRequest;
import com.joelfinance.dto.Contracts.MilestoneView;
import com.joelfinance.dto.Contracts.ProjectionRequest;
import com.joelfinance.dto.Contracts.ProjectionResult;
import com.joelfinance.dto.Contracts.SavedScenario;
import com.joelfinance.dto.Contracts.TransferRequest;
import com.joelfinance.enums.ForexTxnType;
import com.joelfinance.security.CurrentUser;
import com.joelfinance.services.ForexJournalService;
import com.joelfinance.services.ForexProjectionService;
import com.joelfinance.services.ForexService;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/forex")
public class ForexController {
    private final ForexService forexService;
    private final ForexJournalService journalService;
    private final ForexProjectionService projectionService;
    private final CurrentUser currentUser;

    public ForexController(ForexService forexService, ForexJournalService journalService, ForexProjectionService projectionService, CurrentUser currentUser) {
        this.forexService = forexService;
        this.journalService = journalService;
        this.projectionService = projectionService;
        this.currentUser = currentUser;
    }

    @GetMapping("/overview")
    public ApiResponse<ForexOverview> overview(
            @RequestParam(required = false) UUID accountId,
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        var range = DateRanges.resolve(preset, from, to);
        return ApiResponse.ok(forexService.overview(currentUser.require(), accountId, range.from(), range.to()));
    }

    @GetMapping("/accounts")
    public ApiResponse<List<ForexAccountView>> accounts() {
        return ApiResponse.ok(forexService.accounts(currentUser.require()));
    }

    @PostMapping("/accounts")
    public ApiResponse<ForexAccountView> create(@Valid @RequestBody ForexAccountRequest request) {
        return ApiResponse.ok("Forex account created", forexService.create(currentUser.require(), request));
    }

    @PutMapping("/accounts/{id}")
    public ApiResponse<ForexAccountView> update(@PathVariable UUID id, @Valid @RequestBody ForexAccountRequest request) {
        return ApiResponse.ok("Forex account updated", forexService.update(currentUser.require(), id, request));
    }

    @DeleteMapping("/accounts/{id}")
    public ApiResponse<Void> deleteAccount(@PathVariable UUID id) {
        forexService.deleteAccount(currentUser.require(), id);
        return ApiResponse.ok("Forex account deleted", null);
    }

    @PutMapping("/settings/{accountId}")
    public ApiResponse<ForexAccountView> settings(@PathVariable UUID accountId, @Valid @RequestBody ForexAccountRequest request) {
        return update(accountId, request);
    }

    @GetMapping("/journal")
    public ApiResponse<List<JournalView>> journal(
            @RequestParam UUID accountId,
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        var range = DateRanges.resolve(preset, from, to);
        return ApiResponse.ok(journalService.list(currentUser.require(), accountId, range.from(), range.to()));
    }

    @GetMapping("/journal/opening")
    public ApiResponse<Map<String, BigDecimal>> opening(@RequestParam UUID accountId, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return ApiResponse.ok(Map.of("openingBalance", journalService.openingFor(currentUser.require(), accountId, date)));
    }

    @PostMapping("/journal")
    public ApiResponse<JournalView> createJournal(@Valid @RequestBody JournalRequest request) {
        return ApiResponse.ok("Trading day saved", journalService.create(currentUser.require(), request));
    }

    @PutMapping("/journal/{id}")
    public ApiResponse<JournalView> updateJournal(@PathVariable UUID id, @Valid @RequestBody JournalRequest request) {
        return ApiResponse.ok("Trading day updated", journalService.update(currentUser.require(), id, request));
    }

    @DeleteMapping("/journal/{id}")
    public ApiResponse<Void> deleteJournal(@PathVariable UUID id) {
        journalService.delete(currentUser.require(), id);
        return ApiResponse.ok("Trading day removed", null);
    }

    @GetMapping("/transactions")
    public ApiResponse<List<ForexTxnView>> transactions(
            @RequestParam UUID accountId,
            @RequestParam(required = false) String preset,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        var range = DateRanges.resolve(preset, from, to);
        return ApiResponse.ok(journalService.transactions(currentUser.require(), accountId, range.from(), range.to()));
    }

    @PostMapping("/transactions")
    public ApiResponse<JournalView> addTransaction(@Valid @RequestBody ForexTxnRequest request) {
        return ApiResponse.ok("Forex transaction recorded", journalService.addCash(
                currentUser.require(), request.accountId(), request.date(), ForexTxnType.valueOf(request.type().trim().toUpperCase()),
                request.amount(), request.notes(), null));
    }

    @PostMapping("/transfers")
    public ApiResponse<Map<String, UUID>> transfer(@Valid @RequestBody TransferRequest request) {
        UUID incomeId = forexService.transferToPersonal(currentUser.require(), request);
        return ApiResponse.ok("Transfer recorded in forex and personal income", Map.of("incomeTransactionId", incomeId));
    }

    @GetMapping("/targets")
    public ApiResponse<List<ForexAccountView>> targets(@RequestParam(required = false) UUID accountId) {
        return accounts();
    }

    @PostMapping("/targets")
    public ApiResponse<ForexAccountView> saveTargets(@Valid @RequestBody ForexAccountRequest request, @RequestParam UUID accountId) {
        return update(accountId, request);
    }

    @GetMapping("/milestones")
    public ApiResponse<List<MilestoneView>> milestones(@RequestParam UUID accountId) {
        return ApiResponse.ok(forexService.milestones(currentUser.require(), accountId));
    }

    @PostMapping("/milestones")
    public ApiResponse<MilestoneView> addMilestone(@RequestParam UUID accountId, @Valid @RequestBody MilestoneRequest request) {
        return ApiResponse.ok("Milestone added", forexService.addMilestone(currentUser.require(), accountId, request));
    }

    @PutMapping("/milestones/{id}")
    public ApiResponse<MilestoneView> updateMilestone(@PathVariable UUID id, @Valid @RequestBody MilestoneRequest request) {
        return ApiResponse.ok("Milestone updated", forexService.updateMilestone(currentUser.require(), id, request));
    }

    @DeleteMapping("/milestones/{id}")
    public ApiResponse<Void> deleteMilestone(@PathVariable UUID id) {
        forexService.deleteMilestone(currentUser.require(), id);
        return ApiResponse.ok("Milestone removed", null);
    }

    @GetMapping("/allocations")
    public ApiResponse<List<AllocationView>> allocations(@RequestParam UUID accountId) {
        return ApiResponse.ok(forexService.allocations(currentUser.require(), accountId));
    }

    @PostMapping("/allocations")
    public ApiResponse<AllocationView> allocate(@Valid @RequestBody AllocationRequestForex request) {
        return ApiResponse.ok("Profit allocation confirmed", forexService.allocate(currentUser.require(), request));
    }

    @DeleteMapping("/allocations/{id}")
    public ApiResponse<Void> deleteAllocation(@PathVariable UUID id) {
        forexService.deleteAllocation(currentUser.require(), id);
        return ApiResponse.ok("Allocation deleted", null);
    }

    @PostMapping("/projections/calculate")
    public ApiResponse<ProjectionResult> calculate(@Valid @RequestBody ProjectionRequest request) {
        return ApiResponse.ok(projectionService.calculate(currentUser.require(), request));
    }

    @GetMapping("/projections")
    public ApiResponse<List<SavedScenario>> projections(@RequestParam UUID accountId) {
        return ApiResponse.ok(projectionService.saved(currentUser.require(), accountId));
    }

    @GetMapping("/projections/presets")
    public ApiResponse<List<ProjectionRequest>> presets(@RequestParam UUID accountId) {
        return ApiResponse.ok(projectionService.presets(currentUser.require(), accountId));
    }

    @DeleteMapping("/projections/{id}")
    public ApiResponse<Void> deleteProjection(@PathVariable UUID id) {
        projectionService.delete(currentUser.require(), id);
        return ApiResponse.ok("Scenario removed", null);
    }
}
