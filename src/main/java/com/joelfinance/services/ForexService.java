package com.joelfinance.services;

import com.joelfinance.dto.Contracts.AllocationRequestForex;
import com.joelfinance.dto.Contracts.AllocationView;
import com.joelfinance.dto.Contracts.DatePoint;
import com.joelfinance.dto.Contracts.ForexAccountRequest;
import com.joelfinance.dto.Contracts.ForexAccountView;
import com.joelfinance.dto.Contracts.ForexOverview;
import com.joelfinance.dto.Contracts.ForexSnapshot;
import com.joelfinance.dto.Contracts.MilestoneRequest;
import com.joelfinance.dto.Contracts.MilestoneView;
import com.joelfinance.dto.Contracts.MonthPoint;
import com.joelfinance.dto.Contracts.NamedAmount;
import com.joelfinance.dto.Contracts.ProjectionRequest;
import com.joelfinance.dto.Contracts.TransferRequest;
import com.joelfinance.entities.ForexAccount;
import com.joelfinance.entities.ForexDailyJournal;
import com.joelfinance.entities.ForexMilestone;
import com.joelfinance.entities.ForexProfitAllocation;
import com.joelfinance.entities.ForexSettings;
import com.joelfinance.entities.ForexTarget;
import com.joelfinance.entities.IncomeSource;
import com.joelfinance.entities.IncomeTransaction;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.enums.ForexTxnType;
import com.joelfinance.enums.GrowthMethod;
import com.joelfinance.enums.IncomeStatus;
import com.joelfinance.enums.TargetStatus;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.ForexAccountRepository;
import com.joelfinance.repositories.ForexDailyJournalRepository;
import com.joelfinance.repositories.ForexMilestoneRepository;
import com.joelfinance.repositories.ForexProfitAllocationRepository;
import com.joelfinance.repositories.ForexProjectionScenarioRepository;
import com.joelfinance.repositories.ForexSettingsRepository;
import com.joelfinance.repositories.ForexTargetRepository;
import com.joelfinance.repositories.ForexTransactionRepository;
import com.joelfinance.repositories.IncomeSourceRepository;
import com.joelfinance.repositories.IncomeTransactionRepository;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class ForexService {
    private static final BigDecimal MILLION = new BigDecimal("1000000.00");
    private static final List<BigDecimal> DEFAULT_MILESTONES = List.of(
            new BigDecimal("10000"), new BigDecimal("25000"), new BigDecimal("50000"), new BigDecimal("100000"),
            new BigDecimal("150000"), new BigDecimal("250000"), new BigDecimal("350000"), new BigDecimal("500000"),
            new BigDecimal("750000"), MILLION
    );
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private final ForexAccountRepository accountRepository;
    private final ForexSettingsRepository settingsRepository;
    private final ForexDailyJournalRepository journalRepository;
    private final ForexMilestoneRepository milestoneRepository;
    private final ForexTargetRepository targetRepository;
    private final ForexProfitAllocationRepository allocationRepository;
    private final ForexTransactionRepository transactionRepository;
    private final ForexProjectionScenarioRepository scenarioRepository;
    private final IncomeSourceRepository incomeSourceRepository;
    private final IncomeTransactionRepository incomeTransactionRepository;
    private final ForexJournalService journalService;
    private final ForexProjectionService projectionService;
    private final AuditService auditService;

    public ForexService(
            ForexAccountRepository accountRepository,
            ForexSettingsRepository settingsRepository,
            ForexDailyJournalRepository journalRepository,
            ForexMilestoneRepository milestoneRepository,
            ForexTargetRepository targetRepository,
            ForexProfitAllocationRepository allocationRepository,
            ForexTransactionRepository transactionRepository,
            ForexProjectionScenarioRepository scenarioRepository,
            IncomeSourceRepository incomeSourceRepository,
            IncomeTransactionRepository incomeTransactionRepository,
            ForexJournalService journalService,
            ForexProjectionService projectionService,
            AuditService auditService
    ) {
        this.accountRepository = accountRepository;
        this.settingsRepository = settingsRepository;
        this.journalRepository = journalRepository;
        this.milestoneRepository = milestoneRepository;
        this.targetRepository = targetRepository;
        this.allocationRepository = allocationRepository;
        this.transactionRepository = transactionRepository;
        this.scenarioRepository = scenarioRepository;
        this.incomeSourceRepository = incomeSourceRepository;
        this.incomeTransactionRepository = incomeTransactionRepository;
        this.journalService = journalService;
        this.projectionService = projectionService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<ForexAccountView> accounts(UserEntity user) {
        return accountRepository.findByUser_IdOrderByCreatedAtAsc(user.getId()).stream().map(this::toView).toList();
    }

    @Transactional
    public ForexAccountView create(UserEntity user, ForexAccountRequest request) {
        validateSplit(request.reinvestPercent(), request.savingsPercent(), request.withdrawalPercent());
        ForexAccount account = new ForexAccount();
        account.setUser(user);
        account.setName(request.name().trim());
        account.setCurrency(request.currency() == null ? "NAD" : request.currency().toUpperCase());
        account.setStartingBalance(Money.scale(request.startingBalance()));
        account.setStartingDate(request.startingDate());
        account.setStrategyName(request.strategyName());
        account.setActive(true);
        account = accountRepository.save(account);
        ForexSettings settings = new ForexSettings();
        settings.setAccount(account);
        applySettings(settings, request);
        settingsRepository.save(settings);
        int order = 0;
        for (BigDecimal amount : DEFAULT_MILESTONES) {
            ForexMilestone milestone = new ForexMilestone();
            milestone.setAccount(account);
            milestone.setTargetAmount(Money.scale(amount));
            milestone.setName(moneyName(account.getCurrency(), amount));
            milestone.setSortOrder(order++);
            milestone.setCustomMilestone(false);
            milestone.setAchieved(account.getStartingBalance().compareTo(amount) >= 0);
            milestone.setAchievedDate(milestone.isAchieved() ? account.getStartingDate() : null);
            milestoneRepository.save(milestone);
        }
        saveTargets(account, settings);
        auditService.log(user, "CREATE", "FOREX_ACCOUNT", account.getId(), account.getName());
        return toView(account);
    }

    @Transactional
    public ForexAccountView update(UserEntity user, UUID id, ForexAccountRequest request) {
        ForexAccount account = owned(user, id);
        validateSplit(request.reinvestPercent(), request.savingsPercent(), request.withdrawalPercent());
        account.setName(request.name().trim());
        account.setCurrency(request.currency() == null ? account.getCurrency() : request.currency().toUpperCase());
        account.setStartingBalance(Money.scale(request.startingBalance()));
        account.setStartingDate(request.startingDate());
        account.setStrategyName(request.strategyName());
        ForexSettings settings = settingsRepository.findByAccount_Id(account.getId()).orElseThrow();
        applySettings(settings, request);
        saveTargets(account, settings);
        journalService.rebuild(account);
        auditService.log(user, "UPDATE", "FOREX_ACCOUNT", account.getId(), account.getName());
        return toView(account);
    }

    @Transactional(readOnly = true)
    public ForexOverview overview(UserEntity user, UUID accountId, LocalDate from, LocalDate to) {
        List<ForexAccountView> all = accounts(user);
        if (all.isEmpty()) {
            return new ForexOverview(emptySnapshot(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), ForexProjectionService.DISCLAIMER);
        }
        ForexAccount account = accountId == null ? owned(user, all.get(0).id()) : owned(user, accountId);
        ForexSettings settings = settingsRepository.findByAccount_Id(account.getId()).orElseThrow();
        List<ForexDailyJournal> journals = journalRepository.findByAccount_IdOrderByJournalDateAsc(account.getId());
        List<ForexDailyJournal> ranged = journals.stream()
                .filter(item -> !item.getJournalDate().isBefore(from) && !item.getJournalDate().isAfter(to))
                .toList();
        ForexSnapshot snapshot = snapshot(account, settings, journals, ranged);
        List<DatePoint> actual = new ArrayList<>();
        actual.add(new DatePoint(account.getStartingDate(), account.getStartingBalance(), BigDecimal.ZERO));
        BigDecimal runningNet = BigDecimal.ZERO;
        for (ForexDailyJournal journal : journals) {
            runningNet = runningNet.add(journal.getNetResult());
            if (!journal.getJournalDate().isBefore(from) && !journal.getJournalDate().isAfter(to)) {
                actual.add(new DatePoint(journal.getJournalDate(), journal.getClosingBalance(), Money.scale(runningNet)));
            }
        }
        ProjectionRequest projection = new ProjectionRequest(
                account.getId(), account.getStartingBalance(), settings.getDailyGrowthPercent(), settings.getDailyProfitTarget(),
                settings.getTradingDaysPerWeek(), 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                settings.getGrowthMethod() == GrowthMethod.COMPOUND, account.getStartingDate(), settings.getUltimateTarget(),
                "TARGET", false, "Target path"
        );
        List<DatePoint> projected = projectionService.simulate(projection).series().stream()
                .filter(point -> !point.date().isBefore(from) && !point.date().isAfter(to.plusYears(1)))
                .toList();
        BigDecimal profits = ranged.stream().map(ForexDailyJournal::getProfit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal losses = ranged.stream().map(item -> item.getLoss().add(item.getFees())).reduce(BigDecimal.ZERO, BigDecimal::add);
        List<NamedAmount> profitLoss = List.of(
                new NamedAmount("Profit", Money.scale(profits), "#16A36A"),
                new NamedAmount("Loss and fees", Money.scale(losses), "#E5484D")
        );
        Map<YearMonth, BigDecimal> monthly = new LinkedHashMap<>();
        for (ForexDailyJournal journal : ranged) {
            monthly.merge(YearMonth.from(journal.getJournalDate()), journal.getNetResult(), BigDecimal::add);
        }
        List<MonthPoint> months = monthly.entrySet().stream()
                .map(entry -> new MonthPoint(entry.getKey().format(MONTH), entry.getValue().max(BigDecimal.ZERO),
                        entry.getValue().min(BigDecimal.ZERO).abs(), entry.getValue(), BigDecimal.ZERO))
                .toList();
        return new ForexOverview(snapshot, all, ranged.stream().map(item -> journalService.list(user, account.getId(), item.getJournalDate(), item.getJournalDate()).get(0)).toList(),
                actual, projected, profitLoss, months, milestones(user, account.getId()), ForexProjectionService.DISCLAIMER);
    }

    @Transactional(readOnly = true)
    public List<MilestoneView> milestones(UserEntity user, UUID accountId) {
        ForexAccount account = owned(user, accountId);
        BigDecimal current = currentBalance(account);
        return milestoneRepository.findByAccount_IdOrderBySortOrderAscTargetAmountAsc(accountId).stream()
                .map(item -> new MilestoneView(
                        item.getId(), item.getName(), item.getTargetAmount(), item.isAchieved(), item.getAchievedDate(),
                        FinanceCalculationService.percent(current.min(item.getTargetAmount()), item.getTargetAmount()),
                        Money.scale(item.getTargetAmount().subtract(current).max(BigDecimal.ZERO)),
                        item.isCustomMilestone()
                )).toList();
    }

    @Transactional
    public MilestoneView addMilestone(UserEntity user, UUID accountId, MilestoneRequest request) {
        ForexAccount account = owned(user, accountId);
        ForexMilestone milestone = new ForexMilestone();
        milestone.setAccount(account);
        milestone.setName(request.name().trim());
        milestone.setTargetAmount(Money.scale(request.targetAmount()));
        milestone.setCustomMilestone(true);
        milestone.setSortOrder(100);
        milestone.setAchieved(false);
        milestoneRepository.save(milestone);
        journalService.rebuild(account);
        return milestones(user, accountId).stream().filter(item -> item.id().equals(milestone.getId())).findFirst().orElseThrow();
    }

    @Transactional
    public MilestoneView updateMilestone(UserEntity user, UUID id, MilestoneRequest request) {
        ForexMilestone milestone = milestoneRepository.findByIdAndAccount_User_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Milestone not found"));
        milestone.setName(request.name().trim());
        milestone.setTargetAmount(Money.scale(request.targetAmount()));
        journalService.rebuild(milestone.getAccount());
        return milestones(user, milestone.getAccount().getId()).stream().filter(item -> item.id().equals(id)).findFirst().orElseThrow();
    }

    @Transactional
    public void deleteAccount(UserEntity user, UUID id) {
        ForexAccount account = owned(user, id);
        transactionRepository.deleteByAccount_Id(account.getId());
        journalRepository.deleteByAccount_Id(account.getId());
        milestoneRepository.deleteByAccount_Id(account.getId());
        targetRepository.deleteByAccount_Id(account.getId());
        allocationRepository.deleteByAccount_Id(account.getId());
        scenarioRepository.deleteByAccount_Id(account.getId());
        settingsRepository.deleteByAccount_Id(account.getId());
        accountRepository.delete(account);
        auditService.log(user, "DELETE", "FOREX_ACCOUNT", id, account.getName());
    }

    @Transactional
    public void deleteAllocation(UserEntity user, UUID id) {
        ForexProfitAllocation allocation = allocationRepository.findByIdAndAccount_User_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Allocation not found"));
        allocationRepository.delete(allocation);
        auditService.log(user, "DELETE", "FOREX_ALLOCATION", id, allocation.getTotalProfit().toPlainString());
    }

    @Transactional
    public void deleteMilestone(UserEntity user, UUID id) {
        ForexMilestone milestone = milestoneRepository.findByIdAndAccount_User_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Milestone not found"));
        milestoneRepository.delete(milestone);
    }

    @Transactional
    public AllocationView allocate(UserEntity user, AllocationRequestForex request) {
        ForexAccount account = owned(user, request.accountId());
        ForexSettings settings = settingsRepository.findByAccount_Id(account.getId()).orElseThrow();
        if (request.periodEnd().isBefore(request.periodStart())) {
            throw ApiException.badRequest("The period end must be on or after the start");
        }
        BigDecimal total = Money.scale(request.totalProfit());
        ForexProfitAllocation allocation = new ForexProfitAllocation();
        allocation.setAccount(account);
        allocation.setTotalProfit(total);
        allocation.setReinvestedAmount(split(total, settings.getReinvestPercent()));
        allocation.setSavingsAmount(split(total, settings.getSavingsPercent()));
        allocation.setWithdrawalAmount(total.subtract(allocation.getReinvestedAmount()).subtract(allocation.getSavingsAmount()));
        allocation.setPeriodStart(request.periodStart());
        allocation.setPeriodEnd(request.periodEnd());
        allocation.setConfirmed(true);
        allocation.setNotes(request.notes());
        allocationRepository.save(allocation);
        auditService.log(user, "ALLOCATE", "FOREX_ALLOCATION", allocation.getId(), total.toPlainString());
        return allocationView(allocation);
    }

    @Transactional(readOnly = true)
    public List<AllocationView> allocations(UserEntity user, UUID accountId) {
        owned(user, accountId);
        return allocationRepository.findByAccount_IdOrderByPeriodEndDesc(accountId).stream().map(this::allocationView).toList();
    }

    @Transactional
    public UUID transferToPersonal(UserEntity user, TransferRequest request) {
        ForexAccount account = owned(user, request.accountId());
        String ref = UUID.randomUUID().toString();
        journalService.addCash(user, account.getId(), request.date(), ForexTxnType.PERSONAL_TRANSFER, request.amount(),
                request.notes() == null ? "Transfer to personal cash" : request.notes(), ref);
        IncomeSource source = incomeSourceRepository.findByUser_IdAndNameIgnoreCase(user.getId(), "Forex transfer")
                .orElseGet(() -> {
                    IncomeSource created = new IncomeSource();
                    created.setUser(user);
                    created.setName("Forex transfer");
                    created.setCurrency(account.getCurrency());
                    created.setDefaultAmount(Money.scale(request.amount()));
                    created.setActive(true);
                    created.setNotes("Manual transfers from forex. Kept separate from salary.");
                    return incomeSourceRepository.save(created);
                });
        IncomeTransaction income = new IncomeTransaction();
        income.setUser(user);
        income.setSource(source);
        income.setOccurrenceDate(request.date());
        income.setAmount(Money.scale(request.amount()));
        income.setCurrency(account.getCurrency());
        income.setStatus(IncomeStatus.RECEIVED);
        income.setDescription("Forex transfer");
        income.setNotes(request.notes());
        income.setOverridden(true);
        income.setConfirmedAt(Instant.now());
        income.setTransferRef(ref);
        incomeTransactionRepository.save(income);
        auditService.log(user, "TRANSFER", "FOREX_TRANSFER", income.getId(), ref);
        return income.getId();
    }

    public ForexSnapshot snapshotFor(UserEntity user, UUID accountId) {
        if (accountRepository.findByUser_IdOrderByCreatedAtAsc(user.getId()).isEmpty()) {
            return emptySnapshot();
        }
        ForexAccount account = accountId == null
                ? accountRepository.findByUser_IdOrderByCreatedAtAsc(user.getId()).get(0)
                : owned(user, accountId);
        ForexSettings settings = settingsRepository.findByAccount_Id(account.getId()).orElseThrow();
        List<ForexDailyJournal> journals = journalRepository.findByAccount_IdOrderByJournalDateAsc(account.getId());
        YearMonth month = YearMonth.now();
        List<ForexDailyJournal> ranged = journals.stream()
                .filter(item -> YearMonth.from(item.getJournalDate()).equals(month))
                .toList();
        return snapshot(account, settings, journals, ranged);
    }

    private ForexSnapshot snapshot(ForexAccount account, ForexSettings settings, List<ForexDailyJournal> all, List<ForexDailyJournal> ranged) {
        BigDecimal current = all.isEmpty() ? account.getStartingBalance() : all.get(all.size() - 1).getClosingBalance();
        ForexDailyJournal today = all.stream().filter(item -> item.getJournalDate().equals(LocalDate.now())).findFirst().orElse(null);
        BigDecimal daily = today == null ? BigDecimal.ZERO : today.getNetResult();
        BigDecimal monthly = ranged.stream().map(ForexDailyJournal::getNetResult).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal deposits = all.stream().map(ForexDailyJournal::getDeposits).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal withdrawals = all.stream().map(ForexDailyJournal::getWithdrawals).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal net = all.stream().map(ForexDailyJournal::getNetResult).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal target = today == null ? settings.getDailyProfitTarget() : today.getDailyTarget();
        if (settings.getGrowthMethod() == GrowthMethod.COMPOUND && today == null) {
            target = Money.scale(current.multiply(settings.getDailyGrowthPercent()).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP));
        }
        BigDecimal remainingTarget = target.subtract(daily).max(BigDecimal.ZERO);
        int wins = (int) all.stream().filter(item -> item.getNetResult().compareTo(BigDecimal.ZERO) > 0).count();
        int losses = (int) all.stream().filter(item -> item.getNetResult().compareTo(BigDecimal.ZERO) < 0).count();
        int flats = all.size() - wins - losses;
        LocalDate estimate = projectionService.simulate(new ProjectionRequest(
                account.getId(), current, settings.getDailyGrowthPercent(), settings.getDailyProfitTarget(),
                settings.getTradingDaysPerWeek(), 0, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                settings.getGrowthMethod() == GrowthMethod.COMPOUND, LocalDate.now(), settings.getUltimateTarget(),
                "TARGET", false, "Estimate"
        )).estimatedMillionDate();
        boolean limit = today != null && today.getTargetStatus() == TargetStatus.LOSS_LIMIT;
        String tradingStatus = today == null ? TargetStatus.NO_ENTRY.name() : today.getTargetStatus().name();
        return new ForexSnapshot(
                account.getId(), account.getName(), account.getCurrency(), true,
                account.getStartingBalance(), Money.scale(current), Money.scale(daily), Money.scale(monthly),
                Money.scale(target), settings.getDailyMaxLoss(), Money.scale(remainingTarget),
                FinanceCalculationService.percent(daily.max(BigDecimal.ZERO), target),
                FinanceCalculationService.percent(today == null ? BigDecimal.ZERO : today.getLoss(), settings.getDailyMaxLoss()),
                tradingStatus, limit, settings.getUltimateTarget(),
                Money.scale(settings.getUltimateTarget().subtract(current).max(BigDecimal.ZERO)),
                FinanceCalculationService.percent(current, settings.getUltimateTarget()),
                Money.scale(net), Money.scale(deposits), Money.scale(withdrawals),
                FinanceCalculationService.percent(net, account.getStartingBalance()),
                estimate, wins, losses, flats
        );
    }

    private ForexSnapshot emptySnapshot() {
        return new ForexSnapshot(null, null, "NAD", false, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "NO_ENTRY", false,
                MILLION, MILLION, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null, 0, 0, 0);
    }

    private void applySettings(ForexSettings settings, ForexAccountRequest request) {
        settings.setDailyProfitTarget(nz(request.dailyProfitTarget()));
        settings.setDailyMaxLoss(nz(request.dailyMaxLoss()));
        settings.setWeeklyProfitTarget(nz(request.weeklyProfitTarget()));
        settings.setMonthlyProfitTarget(nz(request.monthlyProfitTarget()));
        settings.setAnnualProfitTarget(nz(request.annualProfitTarget()));
        settings.setTradingDaysPerWeek(request.tradingDaysPerWeek() == null ? 5 : request.tradingDaysPerWeek());
        settings.setGrowthMethod(request.growthMethod() == null ? GrowthMethod.FIXED : request.growthMethod());
        settings.setDailyGrowthPercent(request.dailyGrowthPercent() == null ? BigDecimal.ZERO : request.dailyGrowthPercent());
        settings.setUltimateTarget(request.ultimateTarget() == null ? MILLION : Money.scale(request.ultimateTarget()));
        settings.setReinvestPercent(request.reinvestPercent() == null ? new BigDecimal("70.00") : request.reinvestPercent());
        settings.setSavingsPercent(request.savingsPercent() == null ? new BigDecimal("20.00") : request.savingsPercent());
        settings.setWithdrawalPercent(request.withdrawalPercent() == null ? new BigDecimal("10.00") : request.withdrawalPercent());
    }

    private void saveTargets(ForexAccount account, ForexSettings settings) {
        targetRepository.deleteAll(targetRepository.findByAccount_IdOrderByEffectiveFromDesc(account.getId()));
        target(account, "DAILY", settings.getDailyProfitTarget());
        target(account, "WEEKLY", settings.getWeeklyProfitTarget());
        target(account, "MONTHLY", settings.getMonthlyProfitTarget());
        target(account, "ANNUAL", settings.getAnnualProfitTarget());
    }

    private void target(ForexAccount account, String period, BigDecimal amount) {
        ForexTarget target = new ForexTarget();
        target.setAccount(account);
        target.setPeriod(period);
        target.setTargetAmount(Money.scale(amount));
        target.setEffectiveFrom(LocalDate.now());
        targetRepository.save(target);
    }

    private void validateSplit(BigDecimal reinvest, BigDecimal savings, BigDecimal withdrawal) {
        if (reinvest == null && savings == null && withdrawal == null) {
            return;
        }
        BigDecimal sum = nz(reinvest).add(nz(savings)).add(nz(withdrawal));
        if (sum.compareTo(new BigDecimal("100")) != 0) {
            throw ApiException.badRequest("Reinvest, savings and withdrawal percentages must add up to 100");
        }
    }

    private BigDecimal split(BigDecimal total, BigDecimal percent) {
        return total.multiply(percent).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal currentBalance(ForexAccount account) {
        return journalRepository.findByAccount_IdOrderByJournalDateAsc(account.getId()).stream()
                .reduce((first, second) -> second)
                .map(ForexDailyJournal::getClosingBalance)
                .orElse(account.getStartingBalance());
    }

    private ForexAccount owned(UserEntity user, UUID id) {
        return accountRepository.findByIdAndUser_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Forex account not found"));
    }

    private ForexAccountView toView(ForexAccount account) {
        ForexSettings settings = settingsRepository.findByAccount_Id(account.getId()).orElseThrow();
        return new ForexAccountView(
                account.getId(), account.getName(), account.getCurrency(), account.getStartingBalance(), account.getStartingDate(),
                account.getStrategyName(), account.isActive(), currentBalance(account), settings.getDailyProfitTarget(),
                settings.getDailyMaxLoss(), settings.getWeeklyProfitTarget(), settings.getMonthlyProfitTarget(),
                settings.getAnnualProfitTarget(), settings.getTradingDaysPerWeek(), settings.getGrowthMethod().name(),
                settings.getDailyGrowthPercent(), settings.getUltimateTarget(), settings.getReinvestPercent(),
                settings.getSavingsPercent(), settings.getWithdrawalPercent()
        );
    }

    private AllocationView allocationView(ForexProfitAllocation allocation) {
        return new AllocationView(allocation.getId(), allocation.getTotalProfit(), allocation.getReinvestedAmount(),
                allocation.getSavingsAmount(), allocation.getWithdrawalAmount(), allocation.getPeriodStart(),
                allocation.getPeriodEnd(), allocation.isConfirmed(), allocation.getNotes());
    }

    private String moneyName(String currency, BigDecimal amount) {
        String prefix = "NAD".equals(currency) ? "N$" : currency + " ";
        return prefix + amount.toPlainString();
    }

    private BigDecimal nz(BigDecimal value) {
        return Money.scale(value == null ? BigDecimal.ZERO : value);
    }
}
