package com.joelfinance.services;

import com.joelfinance.entities.ExpenseSchedule;
import com.joelfinance.entities.ExpenseTransaction;
import com.joelfinance.entities.IncomeSchedule;
import com.joelfinance.entities.IncomeTransaction;
import com.joelfinance.enums.ExpenseStatus;
import com.joelfinance.enums.IncomeStatus;
import com.joelfinance.repositories.ExpenseScheduleRepository;
import com.joelfinance.repositories.ExpenseTransactionRepository;
import com.joelfinance.repositories.IncomeScheduleRepository;
import com.joelfinance.repositories.IncomeTransactionRepository;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Service
public class OccurrenceWriter {
    private final IncomeScheduleRepository incomeScheduleRepository;
    private final IncomeTransactionRepository incomeTransactionRepository;
    private final ExpenseScheduleRepository expenseScheduleRepository;
    private final ExpenseTransactionRepository expenseTransactionRepository;

    public OccurrenceWriter(
            IncomeScheduleRepository incomeScheduleRepository,
            IncomeTransactionRepository incomeTransactionRepository,
            ExpenseScheduleRepository expenseScheduleRepository,
            ExpenseTransactionRepository expenseTransactionRepository
    ) {
        this.incomeScheduleRepository = incomeScheduleRepository;
        this.incomeTransactionRepository = incomeTransactionRepository;
        this.expenseScheduleRepository = expenseScheduleRepository;
        this.expenseTransactionRepository = expenseTransactionRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insertIncome(UUID scheduleId, LocalDate date) {
        if (incomeTransactionRepository.existsBySchedule_IdAndOccurrenceDate(scheduleId, date)) {
            return;
        }
        IncomeSchedule schedule = incomeScheduleRepository.findById(scheduleId).orElseThrow();
        IncomeTransaction tx = new IncomeTransaction();
        tx.setUser(schedule.getSource().getUser());
        tx.setSource(schedule.getSource());
        tx.setSchedule(schedule);
        tx.setOccurrenceDate(date);
        tx.setAmount(Money.scale(schedule.getAmount()));
        tx.setCurrency(schedule.getCurrency());
        tx.setDescription(schedule.getSource().getName());
        tx.setOverridden(false);
        if (date.isAfter(LocalDate.now())) {
            tx.setStatus(IncomeStatus.EXPECTED);
        } else if (schedule.isAutoConfirm()) {
            tx.setStatus(IncomeStatus.RECEIVED);
            tx.setConfirmedAt(Instant.now());
        } else {
            tx.setStatus(IncomeStatus.DUE);
        }
        incomeTransactionRepository.saveAndFlush(tx);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void insertExpense(UUID scheduleId, LocalDate date) {
        if (expenseTransactionRepository.existsBySchedule_IdAndOccurrenceDate(scheduleId, date)) {
            return;
        }
        ExpenseSchedule schedule = expenseScheduleRepository.findById(scheduleId).orElseThrow();
        ExpenseTransaction tx = new ExpenseTransaction();
        tx.setUser(schedule.getExpense().getUser());
        tx.setExpense(schedule.getExpense());
        tx.setSchedule(schedule);
        tx.setCategory(schedule.getExpense().getCategory());
        tx.setOccurrenceDate(date);
        tx.setAmount(Money.scale(schedule.getAmount()));
        tx.setCurrency(schedule.getCurrency());
        tx.setPaymentMethod(schedule.getPaymentMethod());
        tx.setDescription(schedule.getExpense().getName());
        tx.setNotes(schedule.getExpense().getNotes());
        tx.setOverridden(false);
        LocalDate today = LocalDate.now();
        if (date.isAfter(today)) {
            tx.setStatus(ExpenseStatus.EXPECTED);
        } else if (date.isEqual(today)) {
            tx.setStatus(ExpenseStatus.DUE);
        } else {
            tx.setStatus(ExpenseStatus.OVERDUE);
        }
        expenseTransactionRepository.saveAndFlush(tx);
    }
}
