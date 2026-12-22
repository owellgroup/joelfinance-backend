package com.joelfinance.services;

import com.joelfinance.dto.Contracts.AlertItem;
import com.joelfinance.dto.Contracts.DashboardView;
import com.joelfinance.dto.Contracts.DatePoint;
import com.joelfinance.dto.Contracts.ForexSnapshot;
import com.joelfinance.dto.Contracts.GoalView;
import com.joelfinance.dto.Contracts.MonthlySummary;
import com.joelfinance.dto.Contracts.RecentItem;
import com.joelfinance.entities.ExpenseTransaction;
import com.joelfinance.entities.ForexDailyJournal;
import com.joelfinance.entities.IncomeTransaction;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.enums.ExpenseStatus;
import com.joelfinance.enums.IncomeStatus;
import com.joelfinance.repositories.ExpenseTransactionRepository;
import com.joelfinance.repositories.ForexAccountRepository;
import com.joelfinance.repositories.ForexDailyJournalRepository;
import com.joelfinance.repositories.IncomeTransactionRepository;
import com.joelfinance.utilities.DateRanges;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class DashboardService {
    private final FinanceCalculationService calculationService;
    private final ForexService forexService;
    private final SavingsService savingsService;
    private final IncomeTransactionRepository incomeTransactionRepository;
    private final ExpenseTransactionRepository expenseTransactionRepository;
    private final ForexAccountRepository forexAccountRepository;
    private final ForexDailyJournalRepository journalRepository;

    public DashboardService(
            FinanceCalculationService calculationService,
            ForexService forexService,
            SavingsService savingsService,
            IncomeTransactionRepository incomeTransactionRepository,
            ExpenseTransactionRepository expenseTransactionRepository,
            ForexAccountRepository forexAccountRepository,
            ForexDailyJournalRepository journalRepository
    ) {
        this.calculationService = calculationService;
        this.forexService = forexService;
        this.savingsService = savingsService;
        this.incomeTransactionRepository = incomeTransactionRepository;
        this.expenseTransactionRepository = expenseTransactionRepository;
        this.forexAccountRepository = forexAccountRepository;
        this.journalRepository = journalRepository;
    }

    @Transactional
    public DashboardView overview(UserEntity user, String preset, LocalDate from, LocalDate to, UUID accountId) {
        DateRanges range = DateRanges.resolve(preset, from, to);
        var finance = calculationService.overview(user, range);
        MonthlySummary personal = finance.summary();
        ForexSnapshot forex = forexService.snapshotFor(user, accountId);
        List<RecentItem> recentPersonal = new ArrayList<>();
        incomeTransactionRepository.findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), range.from(), range.to())
                .stream().filter(tx -> tx.getStatus() != IncomeStatus.SKIPPED)
                .forEach(tx -> recentPersonal.add(personalItem(tx)));
        expenseTransactionRepository.findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), range.from(), range.to())
                .stream().filter(tx -> tx.getStatus() != ExpenseStatus.SKIPPED)
                .forEach(tx -> recentPersonal.add(expenseItem(tx)));
        recentPersonal.sort(Comparator.comparing(RecentItem::date).reversed());
        List<RecentItem> recentForex = new ArrayList<>();
        if (forex.accountId() != null) {
            journalRepository.findByAccount_IdAndJournalDateBetweenOrderByJournalDateAsc(forex.accountId(), range.from(), range.to())
                    .forEach(journal -> recentForex.add(new RecentItem(journal.getId(), "FOREX", journal.getJournalDate(), "FOREX", "Trading day",
                            journal.getNetResult(), journal.getTargetStatus().name(), forex.currency())));
        }
        recentForex.sort(Comparator.comparing(RecentItem::date).reversed());
        List<GoalView> savings = savingsService.list(user);
        List<AlertItem> alerts = alerts(personal, finance.upcomingExpenses(), forex);
        List<DatePoint> growth = forex.accountId() == null ? List.of() : forexService.overview(user, forex.accountId(), range.from(), range.to()).actualGrowth();
        return new DashboardView(
                personal,
                forex,
                finance.cashFlow(),
                finance.expenseBreakdown(),
                growth,
                recentPersonal.stream().limit(8).toList(),
                recentForex.stream().limit(8).toList(),
                finance.upcomingIncome(),
                finance.upcomingExpenses(),
                alerts,
                savings,
                forex.accountId() == null ? List.of() : forexService.milestones(user, forex.accountId())
        );
    }

    private List<AlertItem> alerts(MonthlySummary personal, List<com.joelfinance.dto.Contracts.UpcomingItem> expenses, ForexSnapshot forex) {
        List<AlertItem> alerts = new ArrayList<>();
        if (!personal.setupCompleted()) {
            alerts.add(new AlertItem("info", "Finish personal finance setup", "Add your income, pocket money and savings plan."));
        }
        if (!forex.setupCompleted()) {
            alerts.add(new AlertItem("info", "Set up forex capital", "Add a trading account to start the million NAD journey."));
        }
        expenses.stream().filter(item -> "OVERDUE".equals(item.status())).findFirst().ifPresent(item ->
                alerts.add(new AlertItem("danger", "Overdue expense", item.description() + " is still unpaid.")));
        if (personal.pocketRemaining().compareTo(BigDecimal.ZERO) < 0) {
            alerts.add(new AlertItem("warning", "Pocket money overspent", "Spending is above this month's pocket allocation."));
        }
        if (forex.lossLimitReached()) {
            alerts.add(new AlertItem("danger", "Daily loss limit reached", "Today's recorded loss has reached the maximum you set. This is a tracking alert, not a trade instruction."));
        }
        if (personal.unallocated().compareTo(BigDecimal.ZERO) < 0) {
            alerts.add(new AlertItem("warning", "Month is over-allocated", "Planned expenses, pocket money and savings are higher than expected income."));
        }
        return alerts;
    }

    private RecentItem personalItem(IncomeTransaction tx) {
        return new RecentItem(tx.getId(), "INCOME", tx.getOccurrenceDate(), "PERSONAL", tx.getDescription(), tx.getAmount(), tx.getStatus().name(), tx.getCurrency());
    }

    private RecentItem expenseItem(ExpenseTransaction tx) {
        return new RecentItem(tx.getId(), "EXPENSE", tx.getOccurrenceDate(), "PERSONAL", tx.getDescription(), tx.getAmount().negate(), tx.getStatus().name(), tx.getCurrency());
    }
}
