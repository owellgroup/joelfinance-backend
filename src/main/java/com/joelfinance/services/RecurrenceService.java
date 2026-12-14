package com.joelfinance.services;

import com.joelfinance.entities.ExpenseSchedule;
import com.joelfinance.entities.ExpenseTransaction;
import com.joelfinance.entities.FinanceProfile;
import com.joelfinance.entities.ForexDailyJournal;
import com.joelfinance.entities.IncomeSchedule;
import com.joelfinance.entities.IncomeTransaction;
import com.joelfinance.entities.PocketMoneyAllocation;
import com.joelfinance.enums.ExpenseStatus;
import com.joelfinance.enums.IncomeStatus;
import com.joelfinance.enums.ScheduleStatus;
import com.joelfinance.repositories.ExpenseScheduleRepository;
import com.joelfinance.repositories.ExpenseTransactionRepository;
import com.joelfinance.repositories.FinanceProfileRepository;
import com.joelfinance.repositories.ForexDailyJournalRepository;
import com.joelfinance.repositories.IncomeScheduleRepository;
import com.joelfinance.repositories.IncomeTransactionRepository;
import com.joelfinance.repositories.PocketMoneyAllocationRepository;
import com.joelfinance.utilities.Money;
import com.joelfinance.utilities.RecurrenceUtil;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

@Service
public class RecurrenceService {
    private final IncomeScheduleRepository incomeScheduleRepository;
    private final ExpenseScheduleRepository expenseScheduleRepository;
    private final IncomeTransactionRepository incomeTransactionRepository;
    private final ExpenseTransactionRepository expenseTransactionRepository;
    private final FinanceProfileRepository financeProfileRepository;
    private final PocketMoneyAllocationRepository pocketMoneyAllocationRepository;
    private final ForexDailyJournalRepository forexDailyJournalRepository;
    private final OccurrenceWriter occurrenceWriter;
    private final NotificationService notificationService;

    public RecurrenceService(
            IncomeScheduleRepository incomeScheduleRepository,
            ExpenseScheduleRepository expenseScheduleRepository,
            IncomeTransactionRepository incomeTransactionRepository,
            ExpenseTransactionRepository expenseTransactionRepository,
            FinanceProfileRepository financeProfileRepository,
            PocketMoneyAllocationRepository pocketMoneyAllocationRepository,
            ForexDailyJournalRepository forexDailyJournalRepository,
            OccurrenceWriter occurrenceWriter,
            NotificationService notificationService
    ) {
        this.incomeScheduleRepository = incomeScheduleRepository;
        this.expenseScheduleRepository = expenseScheduleRepository;
        this.incomeTransactionRepository = incomeTransactionRepository;
        this.expenseTransactionRepository = expenseTransactionRepository;
        this.financeProfileRepository = financeProfileRepository;
        this.pocketMoneyAllocationRepository = pocketMoneyAllocationRepository;
        this.forexDailyJournalRepository = forexDailyJournalRepository;
        this.occurrenceWriter = occurrenceWriter;
        this.notificationService = notificationService;
    }

    @Transactional
    public void recoverAll() {
        LocalDate today = LocalDate.now();
        incomeTransactionRepository.markDue(today);
        incomeTransactionRepository.autoConfirm(today);
        expenseTransactionRepository.markDue(today);
        expenseTransactionRepository.markOverdue(today);
        LocalDate through = today.plusMonths(6);
        for (IncomeSchedule schedule : incomeScheduleRepository.findByStatus(ScheduleStatus.ACTIVE)) {
            generateIncome(schedule, through);
        }
        for (ExpenseSchedule schedule : expenseScheduleRepository.findByStatus(ScheduleStatus.ACTIVE)) {
            generateExpense(schedule, through);
        }
        ensurePocketAllocations(today, through);
        remind(today);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void generateIncomeById(UUID scheduleId) {
        incomeScheduleRepository.findById(scheduleId).ifPresent(schedule -> generateIncome(schedule, LocalDate.now().plusMonths(6)));
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void generateExpenseById(UUID scheduleId) {
        expenseScheduleRepository.findById(scheduleId).ifPresent(schedule -> generateExpense(schedule, LocalDate.now().plusMonths(6)));
    }

    public void generateIncome(IncomeSchedule schedule, LocalDate through) {
        if (schedule.getStatus() != ScheduleStatus.ACTIVE || schedule.getId() == null) {
            return;
        }
        LocalDate end = schedule.getEndDate() == null ? through : min(schedule.getEndDate(), through);
        for (LocalDate date : RecurrenceUtil.occurrences(
                schedule.getFrequency(),
                schedule.getStartDate(),
                end,
                schedule.getDayOfMonth(),
                schedule.getDayOfWeek(),
                schedule.getSecondDayOfMonth(),
                schedule.getIntervalDays()
        )) {
            try {
                occurrenceWriter.insertIncome(schedule.getId(), date);
            } catch (DataIntegrityViolationException ignored) {
                // The unique occurrence already exists.
            }
        }
    }

    public void generateExpense(ExpenseSchedule schedule, LocalDate through) {
        if (schedule.getStatus() != ScheduleStatus.ACTIVE || schedule.getId() == null) {
            return;
        }
        LocalDate end = schedule.getEndDate() == null ? through : min(schedule.getEndDate(), through);
        for (LocalDate date : RecurrenceUtil.occurrences(
                schedule.getFrequency(),
                schedule.getStartDate(),
                end,
                schedule.getDayOfMonth(),
                schedule.getDayOfWeek(),
                schedule.getSecondDayOfMonth(),
                schedule.getIntervalDays()
        )) {
            try {
                occurrenceWriter.insertExpense(schedule.getId(), date);
            } catch (DataIntegrityViolationException ignored) {
                // The unique occurrence already exists.
            }
        }
    }

    private void ensurePocketAllocations(LocalDate today, LocalDate through) {
        YearMonth cursor = YearMonth.from(today);
        YearMonth last = YearMonth.from(through);
        for (FinanceProfile profile : financeProfileRepository.findAll()) {
            if (!profile.isSetupCompleted()) {
                continue;
            }
            YearMonth month = cursor;
            while (!month.isAfter(last)) {
                final YearMonth current = month;
                pocketMoneyAllocationRepository.findByUser_IdAndYearAndMonth(profile.getUser().getId(), current.getYear(), current.getMonthValue())
                        .orElseGet(() -> {
                            PocketMoneyAllocation allocation = new PocketMoneyAllocation();
                            allocation.setUser(profile.getUser());
                            allocation.setYear(current.getYear());
                            allocation.setMonth(current.getMonthValue());
                            allocation.setAllocatedAmount(Money.scale(profile.getPocketMoneyMonthly()));
                            allocation.setCurrency(profile.getCurrency());
                            allocation.setOverridden(false);
                            return pocketMoneyAllocationRepository.save(allocation);
                        });
                month = month.plusMonths(1);
            }
        }
    }

    private void remind(LocalDate today) {
        LocalDate soon = today.plusDays(3);
        for (IncomeTransaction tx : incomeTransactionRepository.findAll()) {
            if (tx.getStatus() == IncomeStatus.DUE && !tx.getOccurrenceDate().isAfter(soon)) {
                notificationService.notifyOnce(tx.getUser(), "INCOME_DUE", "INCOME", tx.getId(), tx.getOccurrenceDate(),
                        "Income due", tx.getDescription() + " is due and still unconfirmed.");
            }
        }
        for (ExpenseTransaction tx : expenseTransactionRepository.findAll()) {
            if (tx.getStatus() == ExpenseStatus.SKIPPED || tx.getStatus() == ExpenseStatus.PAID) {
                continue;
            }
            if (tx.getStatus() == ExpenseStatus.OVERDUE) {
                notificationService.notifyOnce(tx.getUser(), "EXPENSE_OVERDUE", "EXPENSE", tx.getId(), tx.getOccurrenceDate(),
                        "Expense overdue", tx.getDescription() + " is overdue.");
            } else if (!tx.getOccurrenceDate().isBefore(today) && !tx.getOccurrenceDate().isAfter(soon)) {
                notificationService.notifyOnce(tx.getUser(), "EXPENSE_UPCOMING", "EXPENSE", tx.getId(), tx.getOccurrenceDate(),
                        "Upcoming expense", tx.getDescription() + " is due on " + tx.getOccurrenceDate() + ".");
            }
        }
        for (ForexDailyJournal journal : forexDailyJournalRepository.findAll()) {
            if (journal.getJournalDate().isEqual(today) && journal.getTargetStatus() != null
                    && journal.getTargetStatus().name().equals("LOSS_LIMIT")) {
                notificationService.notifyOnce(journal.getAccount().getUser(), "LOSS_LIMIT", "FOREX_JOURNAL", journal.getId(), today,
                        "Daily loss limit reached", "Today's recorded loss has reached the configured maximum. This is a tracking alert, not a trade instruction.");
            }
        }
    }

    private LocalDate min(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    public List<IncomeStatus> openIncomeStatuses() {
        return List.of(IncomeStatus.EXPECTED, IncomeStatus.DUE);
    }

    public List<ExpenseStatus> openExpenseStatuses() {
        return List.of(ExpenseStatus.EXPECTED, ExpenseStatus.DUE, ExpenseStatus.OVERDUE);
    }
}
