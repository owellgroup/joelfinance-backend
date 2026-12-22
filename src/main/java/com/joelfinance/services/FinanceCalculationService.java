package com.joelfinance.services;

import com.joelfinance.dto.Contracts.CashPosition;
import com.joelfinance.dto.Contracts.FinanceOverview;
import com.joelfinance.dto.Contracts.GoalView;
import com.joelfinance.dto.Contracts.LedgerPage;
import com.joelfinance.dto.Contracts.LedgerRow;
import com.joelfinance.dto.Contracts.MonthPoint;
import com.joelfinance.dto.Contracts.MonthlySummary;
import com.joelfinance.dto.Contracts.NamedAmount;
import com.joelfinance.dto.Contracts.UpcomingItem;
import com.joelfinance.entities.ExpenseTransaction;
import com.joelfinance.entities.FinanceProfile;
import com.joelfinance.entities.FinancialMonthlySummary;
import com.joelfinance.entities.IncomeTransaction;
import com.joelfinance.entities.PocketMoneyAllocation;
import com.joelfinance.entities.PocketMoneyTransaction;
import com.joelfinance.entities.SavingsContribution;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.enums.ExpenseStatus;
import com.joelfinance.enums.IncomeStatus;
import com.joelfinance.repositories.ExpenseTransactionRepository;
import com.joelfinance.repositories.FinanceProfileRepository;
import com.joelfinance.repositories.FinancialMonthlySummaryRepository;
import com.joelfinance.repositories.IncomeTransactionRepository;
import com.joelfinance.repositories.PocketMoneyAllocationRepository;
import com.joelfinance.repositories.PocketMoneyTransactionRepository;
import com.joelfinance.repositories.SavingsContributionRepository;
import com.joelfinance.repositories.SavingsGoalRepository;
import com.joelfinance.utilities.DateRanges;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class FinanceCalculationService {
    private static final DateTimeFormatter MONTH_LABEL = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);
    private final IncomeTransactionRepository incomeTransactionRepository;
    private final ExpenseTransactionRepository expenseTransactionRepository;
    private final PocketMoneyAllocationRepository pocketMoneyAllocationRepository;
    private final PocketMoneyTransactionRepository pocketMoneyTransactionRepository;
    private final SavingsContributionRepository savingsContributionRepository;
    private final SavingsGoalRepository savingsGoalRepository;
    private final FinanceProfileRepository financeProfileRepository;
    private final FinancialMonthlySummaryRepository summaryRepository;
    private final SavingsService savingsService;

    public FinanceCalculationService(
            IncomeTransactionRepository incomeTransactionRepository,
            ExpenseTransactionRepository expenseTransactionRepository,
            PocketMoneyAllocationRepository pocketMoneyAllocationRepository,
            PocketMoneyTransactionRepository pocketMoneyTransactionRepository,
            SavingsContributionRepository savingsContributionRepository,
            SavingsGoalRepository savingsGoalRepository,
            FinanceProfileRepository financeProfileRepository,
            FinancialMonthlySummaryRepository summaryRepository,
            SavingsService savingsService
    ) {
        this.incomeTransactionRepository = incomeTransactionRepository;
        this.expenseTransactionRepository = expenseTransactionRepository;
        this.pocketMoneyAllocationRepository = pocketMoneyAllocationRepository;
        this.pocketMoneyTransactionRepository = pocketMoneyTransactionRepository;
        this.savingsContributionRepository = savingsContributionRepository;
        this.savingsGoalRepository = savingsGoalRepository;
        this.financeProfileRepository = financeProfileRepository;
        this.summaryRepository = summaryRepository;
        this.savingsService = savingsService;
    }

    @Transactional(readOnly = true)
    public CashPosition position(UserEntity user, LocalDate from, LocalDate to) {
        FinanceProfile profile = financeProfileRepository.findByUser_Id(user.getId()).orElse(null);
        String currency = profile == null ? "NAD" : profile.getCurrency();
        BigDecimal income = incomeTransactionRepository
                .findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), from, to).stream()
                .filter(tx -> tx.getStatus() != IncomeStatus.SKIPPED)
                .map(IncomeTransaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expenses = expenseTransactionRepository
                .findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), from, to).stream()
                .filter(tx -> tx.getStatus() != ExpenseStatus.SKIPPED)
                .map(ExpenseTransaction::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CashPosition(Money.scale(income), Money.scale(expenses), Money.scale(income.subtract(expenses)), currency);
    }

    @Transactional
    public MonthlySummary summarize(UserEntity user, YearMonth month) {
        FinanceProfile profile = financeProfileRepository.findByUser_Id(user.getId()).orElse(null);
        String currency = profile == null ? "NAD" : profile.getCurrency();
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        List<IncomeTransaction> income = incomeTransactionRepository
                .findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), from, to);
        List<ExpenseTransaction> expenses = expenseTransactionRepository
                .findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), from, to);
        BigDecimal expectedIncome = BigDecimal.ZERO;
        BigDecimal receivedIncome = BigDecimal.ZERO;
        for (IncomeTransaction tx : income) {
            if (tx.getStatus() == IncomeStatus.SKIPPED) {
                continue;
            }
            expectedIncome = expectedIncome.add(tx.getAmount());
            if (tx.getStatus() == IncomeStatus.RECEIVED) {
                receivedIncome = receivedIncome.add(tx.getAmount());
            }
        }
        BigDecimal paid = BigDecimal.ZERO;
        BigDecimal committed = BigDecimal.ZERO;
        for (ExpenseTransaction tx : expenses) {
            if (tx.getStatus() == ExpenseStatus.SKIPPED) {
                continue;
            }
            if (tx.getStatus() == ExpenseStatus.PAID) {
                paid = paid.add(tx.getAmount());
            } else {
                committed = committed.add(tx.getAmount());
            }
        }
        BigDecimal pocketAllocated = pocketMoneyAllocationRepository
                .findByUser_IdAndYearAndMonth(user.getId(), month.getYear(), month.getMonthValue())
                .map(PocketMoneyAllocation::getAllocatedAmount)
                .orElse(profile == null ? BigDecimal.ZERO : profile.getPocketMoneyMonthly());
        BigDecimal pocketSpent = pocketMoneyTransactionRepository
                .findByUser_IdAndSpentDateBetweenOrderBySpentDateAsc(user.getId(), from, to)
                .stream().map(PocketMoneyTransaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal savingsAllocated = profile == null ? BigDecimal.ZERO : profile.getMonthlySavings();
        BigDecimal savingsConfirmed = savingsContributionRepository
                .findByUser_IdAndContributionDateBetween(user.getId(), from, to).stream()
                .filter(SavingsContribution::isConfirmed)
                .map(SavingsContribution::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal plannedExpenses = paid.add(committed);
        BigDecimal unallocated = expectedIncome.subtract(plannedExpenses).subtract(pocketAllocated).subtract(savingsAllocated);
        BigDecimal actual = receivedIncome.subtract(paid).subtract(pocketSpent).subtract(savingsConfirmed);
        MonthlySummary summary = new MonthlySummary(
                month.getYear(),
                month.getMonthValue(),
                currency,
                Money.scale(expectedIncome),
                Money.scale(receivedIncome),
                Money.scale(paid),
                Money.scale(committed),
                Money.scale(pocketAllocated),
                Money.scale(pocketSpent),
                Money.scale(pocketAllocated.subtract(pocketSpent)),
                Money.scale(savingsAllocated),
                Money.scale(savingsConfirmed),
                Money.scale(unallocated),
                Money.scale(actual),
                Money.scale(unallocated),
                profile != null && profile.isSetupCompleted()
        );
        persist(user, summary);
        return summary;
    }

    @Transactional(readOnly = true)
    public BigDecimal actualCashBefore(UUID userId, LocalDate date) {
        BigDecimal received = Money.nz(incomeTransactionRepository.sumReceivedBefore(userId, date));
        BigDecimal paid = Money.nz(expenseTransactionRepository.sumPaidBefore(userId, date));
        BigDecimal pocket = Money.nz(pocketMoneyTransactionRepository.sumSpentBefore(userId, date));
        BigDecimal savings = Money.nz(savingsContributionRepository.sumConfirmedBefore(userId, date));
        return Money.scale(received.subtract(paid).subtract(pocket).subtract(savings));
    }

    @Transactional
    public FinanceOverview overview(UserEntity user, DateRanges range) {
        YearMonth endMonth = YearMonth.from(range.to());
        MonthlySummary summary = summarize(user, endMonth);
        List<MonthPoint> months = new ArrayList<>();
        YearMonth cursor = YearMonth.from(range.from());
        while (!cursor.isAfter(endMonth)) {
            MonthlySummary point = cursor.equals(endMonth) ? summary : summarize(user, cursor);
            months.add(new MonthPoint(
                    cursor.format(MONTH_LABEL),
                    point.totalExpectedIncome(),
                    point.totalPaidExpenses().add(point.totalCommittedUnpaid()),
                    point.totalExpectedIncome().subtract(point.totalPaidExpenses().add(point.totalCommittedUnpaid())),
                    point.savingsConfirmed()
            ));
            cursor = cursor.plusMonths(1);
        }
        Map<String, BigDecimal> byCategory = new LinkedHashMap<>();
        Map<String, String> colors = new LinkedHashMap<>();
        for (ExpenseTransaction tx : expenseTransactionRepository
                .findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), range.from(), range.to())) {
            if (tx.getStatus() == ExpenseStatus.SKIPPED) {
                continue;
            }
            String name = tx.getCategory().getName();
            byCategory.merge(name, tx.getAmount(), BigDecimal::add);
            colors.putIfAbsent(name, tx.getCategory().getColor());
        }
        List<NamedAmount> breakdown = byCategory.entrySet().stream()
                .map(entry -> new NamedAmount(entry.getKey(), Money.scale(entry.getValue()), colors.get(entry.getKey())))
                .sorted(Comparator.comparing(NamedAmount::amount).reversed())
                .toList();
        List<GoalView> goals = savingsService.list(user);
        LocalDate today = LocalDate.now();
        LocalDate horizon = today.plusDays(21);
        List<UpcomingItem> upcomingIncome = incomeTransactionRepository
                .findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), today, horizon).stream()
                .filter(tx -> tx.getStatus() == IncomeStatus.EXPECTED || tx.getStatus() == IncomeStatus.DUE)
                .map(tx -> new UpcomingItem(tx.getId(), tx.getOccurrenceDate(), "INCOME", tx.getDescription(), tx.getAmount(), tx.getStatus().name(), tx.getCurrency()))
                .toList();
        List<UpcomingItem> upcomingExpenses = expenseTransactionRepository
                .findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), today.minusDays(7), horizon).stream()
                .filter(tx -> tx.getStatus() == ExpenseStatus.EXPECTED || tx.getStatus() == ExpenseStatus.DUE || tx.getStatus() == ExpenseStatus.OVERDUE)
                .map(tx -> new UpcomingItem(tx.getId(), tx.getOccurrenceDate(), "EXPENSE", tx.getDescription(), tx.getAmount(), tx.getStatus().name(), tx.getCurrency()))
                .toList();
        NamedAmount pocket = new NamedAmount("Pocket money", summary.pocketRemaining(), "#FF8A00");
        return new FinanceOverview(summary, months, breakdown, months, pocket, goals, upcomingIncome, upcomingExpenses);
    }

    @Transactional(readOnly = true)
    public LedgerPage ledger(UserEntity user, DateRanges range, String query, String category, String status, String kind, int page, int size, String sort, String direction) {
        List<LedgerRow> rows = new ArrayList<>();
        boolean wantIncome = kind == null || kind.isBlank() || kind.equalsIgnoreCase("ALL") || kind.equalsIgnoreCase("INCOME");
        boolean wantExpense = kind == null || kind.isBlank() || kind.equalsIgnoreCase("ALL") || kind.equalsIgnoreCase("EXPENSE");
        if (wantIncome) {
            for (IncomeTransaction tx : incomeTransactionRepository.findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), range.from(), range.to())) {
                if (tx.getStatus() == IncomeStatus.SKIPPED) {
                    continue;
                }
                rows.add(new LedgerRow(tx.getId(), "INCOME", tx.getOccurrenceDate(), tx.getDescription(), "Income",
                        tx.getAmount(), BigDecimal.ZERO, tx.getStatus().name(), BigDecimal.ZERO, tx.getCurrency(), null,
                        tx.getSource() == null ? null : tx.getSource().getId()));
            }
        }
        if (wantExpense) {
            for (ExpenseTransaction tx : expenseTransactionRepository.findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), range.from(), range.to())) {
                if (tx.getStatus() == ExpenseStatus.SKIPPED) {
                    continue;
                }
                rows.add(new LedgerRow(tx.getId(), "EXPENSE", tx.getOccurrenceDate(), tx.getDescription(), tx.getCategory().getName(),
                        BigDecimal.ZERO, tx.getAmount(), tx.getStatus().name(), BigDecimal.ZERO, tx.getCurrency(), tx.getCategory().getId(),
                        tx.getExpense() == null ? null : tx.getExpense().getId()));
            }
        }
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<LedgerRow> filtered = rows.stream().filter(row -> {
            if (!needle.isEmpty() && !row.description().toLowerCase(Locale.ROOT).contains(needle)
                    && !row.category().toLowerCase(Locale.ROOT).contains(needle)
                    && !row.status().toLowerCase(Locale.ROOT).contains(needle)) {
                return false;
            }
            if (category != null && !category.isBlank() && !category.equalsIgnoreCase("ALL") && !row.category().equalsIgnoreCase(category)) {
                return false;
            }
            return status == null || status.isBlank() || status.equalsIgnoreCase("ALL") || row.status().equalsIgnoreCase(status);
        }).toList();
        Comparator<LedgerRow> comparator = switch (sort == null ? "date" : sort) {
            case "description" -> Comparator.comparing(LedgerRow::description, String.CASE_INSENSITIVE_ORDER);
            case "category" -> Comparator.comparing(LedgerRow::category, String.CASE_INSENSITIVE_ORDER);
            case "amount" -> Comparator.comparing((LedgerRow row) -> row.income().add(row.expense()));
            case "status" -> Comparator.comparing(LedgerRow::status);
            default -> Comparator.comparing(LedgerRow::date);
        };
        if (!"desc".equalsIgnoreCase(direction) && (sort == null || sort.equals("date"))) {
            comparator = comparator.thenComparing(row -> "INCOME".equals(row.kind()) ? 0 : 1);
        }
        if ("desc".equalsIgnoreCase(direction)) {
            comparator = comparator.reversed();
        }
        List<LedgerRow> sorted = filtered.stream().sorted(comparator).toList();
        BigDecimal opening = actualCashBefore(user.getId(), range.from());
        BigDecimal running = opening;
        List<LedgerRow> withBalance = new ArrayList<>();
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalExpense = BigDecimal.ZERO;
        for (LedgerRow row : sorted.stream().sorted(Comparator.comparing(LedgerRow::date)).toList()) {
            if (!"SKIPPED".equals(row.status())) {
                running = running.add(row.income()).subtract(row.expense());
                totalIncome = totalIncome.add(row.income());
                totalExpense = totalExpense.add(row.expense());
            }
            withBalance.add(copyBalance(row, Money.scale(running)));
        }
        if ("desc".equalsIgnoreCase(direction) && (sort == null || sort.equals("date"))) {
            withBalance.sort(Comparator.comparing(LedgerRow::date).reversed());
        } else if (sort != null && !sort.equals("date")) {
            withBalance.sort(comparator);
        }
        int safeSize = Math.min(Math.max(size, 1), 200);
        int safePage = Math.max(page, 0);
        int fromIndex = Math.min(safePage * safeSize, withBalance.size());
        int toIndex = Math.min(fromIndex + safeSize, withBalance.size());
        return new LedgerPage(withBalance.subList(fromIndex, toIndex), safePage, safeSize, withBalance.size(),
                Money.scale(totalIncome), Money.scale(totalExpense), opening, Money.scale(running));
    }

    private LedgerRow copyBalance(LedgerRow row, BigDecimal balance) {
        return new LedgerRow(row.id(), row.kind(), row.date(), row.description(), row.category(),
                Money.scale(row.income()), Money.scale(row.expense()), row.status(), balance, row.currency(), row.categoryId(), row.parentId());
    }

    private void persist(UserEntity user, MonthlySummary summary) {
        FinancialMonthlySummary entity = summaryRepository
                .findByUser_IdAndYearAndMonth(user.getId(), summary.year(), summary.month())
                .orElseGet(FinancialMonthlySummary::new);
        entity.setUser(user);
        entity.setYear(summary.year());
        entity.setMonth(summary.month());
        entity.setCurrency(summary.currency());
        entity.setTotalExpectedIncome(summary.totalExpectedIncome());
        entity.setTotalReceivedIncome(summary.totalReceivedIncome());
        entity.setTotalPaidExpenses(summary.totalPaidExpenses());
        entity.setTotalCommittedUnpaid(summary.totalCommittedUnpaid());
        entity.setPocketAllocated(summary.pocketAllocated());
        entity.setPocketSpent(summary.pocketSpent());
        entity.setSavingsAllocated(summary.savingsAllocated());
        entity.setSavingsConfirmed(summary.savingsConfirmed());
        entity.setUnallocated(summary.unallocated());
        entity.setActualCash(summary.actualCash());
        entity.setProjectedRemaining(summary.projectedRemaining());
        summaryRepository.save(entity);
    }

    public static BigDecimal percent(BigDecimal part, BigDecimal whole) {
        if (whole == null || whole.compareTo(BigDecimal.ZERO) == 0) {
            return Money.ZERO;
        }
        return part.multiply(new BigDecimal("100")).divide(whole, 2, RoundingMode.HALF_UP);
    }
}
