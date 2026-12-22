package com.joelfinance.services;

import com.joelfinance.dto.Contracts.BudgetRow;
import com.joelfinance.dto.Contracts.GoalView;
import com.joelfinance.dto.Contracts.JournalView;
import com.joelfinance.dto.Contracts.MonthlySummary;
import com.joelfinance.dto.Contracts.PocketView;
import com.joelfinance.dto.Contracts.ReportTable;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.utilities.DateRanges;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class ReportService {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);
    private final FinanceCalculationService calculationService;
    private final PocketMoneyService pocketMoneyService;
    private final SavingsService savingsService;
    private final BudgetService budgetService;
    private final ForexJournalService journalService;
    private final ForexService forexService;

    public ReportService(
            FinanceCalculationService calculationService,
            PocketMoneyService pocketMoneyService,
            SavingsService savingsService,
            BudgetService budgetService,
            ForexJournalService journalService,
            ForexService forexService
    ) {
        this.calculationService = calculationService;
        this.pocketMoneyService = pocketMoneyService;
        this.savingsService = savingsService;
        this.budgetService = budgetService;
        this.journalService = journalService;
        this.forexService = forexService;
    }

    @Transactional
    public ReportTable personal(UserEntity user, String report, String preset, LocalDate from, LocalDate to) {
        DateRanges range = DateRanges.resolve(preset, from, to);
        String key = report == null ? "cashflow" : report.toLowerCase(Locale.ROOT);
        return switch (key) {
            case "income" -> income(user, range);
            case "expense", "yearly-expense" -> expenses(user, range, key);
            case "savings" -> savings(user);
            case "category" -> category(user, range);
            case "pocket" -> pocket(user, range);
            default -> cashFlow(user, range);
        };
    }

    @Transactional
    public ReportTable forex(UserEntity user, String report, UUID accountId, String preset, LocalDate from, LocalDate to) {
        if (forexService.accounts(user).isEmpty()) {
            return new ReportTable("Forex", "NAD", List.of("Message"), List.of(List.of("Set up a forex account to generate this report.")), List.of());
        }
        UUID id = accountId == null ? forexService.accounts(user).get(0).id() : accountId;
        DateRanges range = DateRanges.resolve(preset, from, to);
        String key = report == null ? "journal" : report.toLowerCase(Locale.ROOT);
        var overview = forexService.overview(user, id, range.from(), range.to());
        return switch (key) {
            case "weekly", "monthly", "yearly" -> performance(overview.journal(), overview.snapshot().currency(), key);
            case "growth" -> growth(overview);
            case "pnl" -> pnl(overview.journal(), overview.snapshot().currency());
            case "targets" -> targets(overview);
            case "million" -> million(user, id);
            default -> journal(overview.journal(), overview.snapshot().currency());
        };
    }

    private ReportTable income(UserEntity user, DateRanges range) {
        var page = calculationService.ledger(user, range, null, null, null, "INCOME", 0, 200, "date", "asc");
        List<List<String>> rows = page.items().stream()
                .map(row -> List.of(DATE.format(row.date()), row.description(), money(row.currency(), row.income()), row.status()))
                .toList();
        return new ReportTable("Income report", currency(user), List.of("Date", "Description", "Amount", "Status"), rows,
                List.of("", "Total", money(currency(user), page.totalIncome()), ""),
                page.items().stream().map(row -> row.id().toString()).toList(),
                page.items().stream().map(row -> "INCOME").toList());
    }

    private ReportTable expenses(UserEntity user, DateRanges range, String key) {
        var page = calculationService.ledger(user, range, null, null, null, "EXPENSE", 0, 200, "date", "asc");
        List<List<String>> rows = page.items().stream()
                .map(row -> List.of(DATE.format(row.date()), row.description(), row.category(), money(row.currency(), row.expense()), row.status()))
                .toList();
        String title = "yearly-expense".equals(key) ? "Expense report" : "Expense report";
        return new ReportTable(title, currency(user), List.of("Date", "Description", "Category", "Amount", "Status"), rows,
                List.of("", "", "Total", money(currency(user), page.totalExpense()), ""),
                page.items().stream().map(row -> row.id().toString()).toList(),
                page.items().stream().map(row -> "EXPENSE").toList());
    }

    private ReportTable cashFlow(UserEntity user, DateRanges range) {
        List<String> columns = List.of("Month", "Expected income", "Received income", "Paid expenses", "Committed", "Actual cash", "Projected remaining");
        List<List<String>> rows = new ArrayList<>();
        YearMonth cursor = YearMonth.from(range.from());
        YearMonth end = YearMonth.from(range.to());
        while (!cursor.isAfter(end)) {
            MonthlySummary summary = calculationService.summarize(user, cursor);
            rows.add(List.of(cursor.toString(), money(summary.currency(), summary.totalExpectedIncome()), money(summary.currency(), summary.totalReceivedIncome()),
                    money(summary.currency(), summary.totalPaidExpenses()), money(summary.currency(), summary.totalCommittedUnpaid()),
                    money(summary.currency(), summary.actualCash()), money(summary.currency(), summary.projectedRemaining())));
            cursor = cursor.plusMonths(1);
        }
        return new ReportTable("Cash-flow report", currency(user), columns, rows, List.of());
    }

    private ReportTable category(UserEntity user, DateRanges range) {
        YearMonth month = YearMonth.from(range.to());
        List<BudgetRow> rows = budgetService.list(user, month.getYear(), month.getMonthValue());
        return new ReportTable("Category spending", currency(user), List.of("Category", "Budget", "Spent", "Remaining"),
                rows.stream().filter(row -> row.spent().compareTo(BigDecimal.ZERO) > 0 || row.budget().compareTo(BigDecimal.ZERO) > 0)
                        .map(row -> List.of(row.category(), money(currency(user), row.budget()), money(currency(user), row.spent()), money(currency(user), row.remaining())))
                        .toList(), List.of());
    }

    private ReportTable pocket(UserEntity user, DateRanges range) {
        YearMonth month = YearMonth.from(range.to());
        PocketView pocket = pocketMoneyService.overview(user, month.getYear(), month.getMonthValue());
        List<List<String>> rows = new ArrayList<>();
        List<String> rowIds = new ArrayList<>();
        List<String> rowKinds = new ArrayList<>();
        rows.add(List.of("Allocation", money(pocket.currency(), pocket.allocated())));
        rows.add(List.of("Spent", money(pocket.currency(), pocket.spent())));
        rows.add(List.of("Remaining", money(pocket.currency(), pocket.remaining())));
        rowIds.add("");
        rowIds.add("");
        rowIds.add("");
        rowKinds.add("");
        rowKinds.add("");
        rowKinds.add("");
        pocket.transactions().forEach(tx -> {
            rows.add(List.of(DATE.format(tx.date()) + " " + tx.description(), money(pocket.currency(), tx.amount())));
            rowIds.add(tx.id().toString());
            rowKinds.add("POCKET");
        });
        return new ReportTable("Pocket money report", pocket.currency(), List.of("Item", "Amount"), rows, List.of(), rowIds, rowKinds);
    }

    private ReportTable savings(UserEntity user) {
        List<GoalView> goals = savingsService.list(user);
        return new ReportTable("Savings report", currency(user), List.of("Goal", "Target", "Confirmed", "Pending", "Progress"),
                goals.stream().map(goal -> List.of(goal.name(), money(goal.currency(), goal.targetAmount()), money(goal.currency(), goal.confirmedAmount()),
                        money(goal.currency(), goal.pendingAmount()), goal.progressPercent().toPlainString() + "%")).toList(), List.of(),
                goals.stream().map(goal -> goal.id().toString()).toList(),
                goals.stream().map(goal -> "GOAL").toList());
    }

    private ReportTable journal(List<JournalView> journals, String currency) {
        return new ReportTable("Daily trading journal", currency,
                List.of("Date", "Opening", "Profit", "Loss", "Fees", "Net", "Closing", "Target", "Status"),
                journals.stream().map(row -> List.of(DATE.format(row.date()), money(currency, row.openingBalance()), money(currency, row.profit()),
                        money(currency, row.loss()), money(currency, row.fees()), money(currency, row.netResult()), money(currency, row.closingBalance()),
                        money(currency, row.dailyTarget()), row.targetStatus())).toList(), List.of(),
                journals.stream().map(row -> row.id().toString()).toList(),
                journals.stream().map(row -> "JOURNAL").toList());
    }

    private ReportTable performance(List<JournalView> journals, String currency, String key) {
        return new ReportTable(key.substring(0, 1).toUpperCase(Locale.ROOT) + key.substring(1) + " performance", currency,
                List.of("Date", "Net result", "Closing balance", "Status"),
                journals.stream().map(row -> List.of(DATE.format(row.date()), money(currency, row.netResult()), money(currency, row.closingBalance()), row.targetStatus())).toList(),
                List.of(),
                journals.stream().map(row -> row.id().toString()).toList(),
                journals.stream().map(row -> "JOURNAL").toList());
    }

    private ReportTable growth(com.joelfinance.dto.Contracts.ForexOverview overview) {
        return new ReportTable("Capital growth", overview.snapshot().currency(), List.of("Date", "Balance", "Cumulative net"),
                overview.actualGrowth().stream().map(point -> List.of(DATE.format(point.date()), money(overview.snapshot().currency(), point.balance()),
                        money(overview.snapshot().currency(), point.net()))).toList(), List.of());
    }

    private ReportTable pnl(List<JournalView> journals, String currency) {
        BigDecimal profit = journals.stream().map(JournalView::profit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal loss = journals.stream().map(row -> row.loss().add(row.fees())).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ReportTable("Profit and loss", currency, List.of("Item", "Amount"), List.of(
                List.of("Profit", money(currency, profit)),
                List.of("Loss and fees", money(currency, loss)),
                List.of("Net", money(currency, profit.subtract(loss)))
        ), List.of());
    }

    private ReportTable targets(com.joelfinance.dto.Contracts.ForexOverview overview) {
        var account = overview.accounts().stream().filter(item -> item.id().equals(overview.snapshot().accountId())).findFirst().orElse(null);
        if (account == null) {
            throw ApiException.notFound("Forex account not found");
        }
        return new ReportTable("Target achievement", account.currency(), List.of("Target", "Amount", "Progress"), List.of(
                List.of("Daily", money(account.currency(), account.dailyProfitTarget()), overview.snapshot().targetPercent().toPlainString() + "%"),
                List.of("Weekly", money(account.currency(), account.weeklyProfitTarget()), ""),
                List.of("Monthly", money(account.currency(), account.monthlyProfitTarget()), money(account.currency(), overview.snapshot().monthlyProfitLoss())),
                List.of("Annual", money(account.currency(), account.annualProfitTarget()), "")
        ), List.of());
    }

    private ReportTable million(UserEntity user, UUID accountId) {
        var snapshot = forexService.snapshotFor(user, accountId);
        var milestones = forexService.milestones(user, accountId);
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of("Current balance", money(snapshot.currency(), snapshot.currentBalance())));
        rows.add(List.of("Ultimate target", money(snapshot.currency(), snapshot.ultimateTarget())));
        rows.add(List.of("Remaining", money(snapshot.currency(), snapshot.remainingToUltimate())));
        rows.add(List.of("Completed", snapshot.progressPercent().toPlainString() + "%"));
        milestones.forEach(item -> rows.add(List.of(item.name(), item.achieved() ? "Reached " + item.achievedDate() : item.progressPercent().toPlainString() + "%")));
        return new ReportTable("Million NAD progress", snapshot.currency(), List.of("Item", "Value"), rows, List.of(ForexProjectionService.DISCLAIMER));
    }

    private String currency(UserEntity user) {
        return "NAD";
    }

    public static String money(String currency, BigDecimal amount) {
        String prefix = "NAD".equalsIgnoreCase(currency) ? "N$" : currency + " ";
        return prefix + String.format(Locale.ENGLISH, "%,.2f", Money.nz(amount));
    }
}
