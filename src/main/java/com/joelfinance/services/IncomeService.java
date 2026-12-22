package com.joelfinance.services;

import com.joelfinance.dto.Contracts.CashPosition;
import com.joelfinance.dto.Contracts.IncomeBundle;
import com.joelfinance.dto.Contracts.IncomeCreateRequest;
import com.joelfinance.dto.Contracts.IncomeSourceView;
import com.joelfinance.dto.Contracts.LedgerRow;
import com.joelfinance.dto.Contracts.ScheduleUpdate;
import com.joelfinance.dto.Contracts.TransactionUpdate;
import com.joelfinance.entities.IncomeSchedule;
import com.joelfinance.entities.IncomeSource;
import com.joelfinance.entities.IncomeTransaction;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.enums.ChangeScope;
import com.joelfinance.enums.Frequency;
import com.joelfinance.enums.IncomeStatus;
import com.joelfinance.enums.ScheduleStatus;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.IncomeScheduleRepository;
import com.joelfinance.repositories.IncomeSourceRepository;
import com.joelfinance.repositories.IncomeTransactionRepository;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class IncomeService {
    private final IncomeSourceRepository sourceRepository;
    private final IncomeScheduleRepository scheduleRepository;
    private final IncomeTransactionRepository transactionRepository;
    private final RecurrenceService recurrenceService;
    private final AuditService auditService;
    private final FinanceCalculationService calculationService;

    public IncomeService(
            IncomeSourceRepository sourceRepository,
            IncomeScheduleRepository scheduleRepository,
            IncomeTransactionRepository transactionRepository,
            RecurrenceService recurrenceService,
            AuditService auditService,
            FinanceCalculationService calculationService
    ) {
        this.sourceRepository = sourceRepository;
        this.scheduleRepository = scheduleRepository;
        this.transactionRepository = transactionRepository;
        this.recurrenceService = recurrenceService;
        this.auditService = auditService;
        this.calculationService = calculationService;
    }

    @Transactional
    public IncomeSourceView create(UserEntity user, IncomeCreateRequest request) {
        IncomeSource source = new IncomeSource();
        source.setUser(user);
        source.setName(request.name().trim());
        source.setCurrency(request.currency().toUpperCase());
        source.setDefaultAmount(Money.scale(request.amount()));
        source.setActive(true);
        source.setNotes(request.notes());
        source = sourceRepository.save(source);
        IncomeSchedule schedule = scheduleFrom(source, request);
        schedule = scheduleRepository.save(schedule);
        generateIncomeLater(schedule.getId());
        auditService.log(user, "CREATE", "INCOME_SOURCE", source.getId(), source.getName());
        return toView(source, schedule);
    }

    @Transactional(readOnly = true)
    public IncomeBundle list(UserEntity user, LocalDate from, LocalDate to) {
        List<IncomeSourceView> sources = sourceRepository.findByUser_IdOrderByNameAsc(user.getId()).stream()
                .filter(IncomeSource::isActive)
                .map(source -> {
                    IncomeSchedule schedule = scheduleRepository.findBySource_Id(source.getId()).stream()
                            .filter(item -> item.getStatus() != ScheduleStatus.TERMINATED)
                            .findFirst()
                            .orElse(null);
                    return toView(source, schedule);
                }).toList();
        List<LedgerRow> transactions = transactionRepository
                .findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), from, to).stream()
                .filter(tx -> tx.getStatus() != IncomeStatus.SKIPPED)
                .map(tx -> new LedgerRow(tx.getId(), "INCOME", tx.getOccurrenceDate(), tx.getDescription(), "Income",
                        tx.getAmount(), BigDecimal.ZERO, tx.getStatus().name(), BigDecimal.ZERO, tx.getCurrency(), null,
                        tx.getSource() == null ? null : tx.getSource().getId()))
                .toList();
        CashPosition position = calculationService.position(user, from, to);
        return new IncomeBundle(sources, transactions, position);
    }

    @Transactional
    public IncomeSourceView updateSchedule(UserEntity user, UUID sourceId, ScheduleUpdate request) {
        IncomeSource source = sourceRepository.findByIdAndUser_Id(sourceId, user.getId())
                .orElseThrow(() -> ApiException.notFound("Income source not found"));
        IncomeSchedule schedule = activeSchedule(source.getId());
        if (request.name() != null && !request.name().isBlank()) {
            source.setName(request.name().trim());
        }
        if (request.notes() != null) {
            source.setNotes(request.notes());
        }
        if (request.autoConfirm() != null && schedule != null) {
            schedule.setAutoConfirm(request.autoConfirm());
        }
        if (request.endDate() != null && schedule != null) {
            schedule.setEndDate(request.endDate());
        }
        if (request.amount() != null && schedule != null) {
            schedule.setAmount(Money.scale(request.amount()));
            source.setDefaultAmount(schedule.getAmount());
            applyFutureAmounts(schedule, LocalDate.now(), ChangeScope.ALL_FUTURE);
        }
        if (request.status() != null && schedule != null) {
            ScheduleStatus status = ScheduleStatus.valueOf(request.status().trim().toUpperCase());
            schedule.setStatus(status);
            if (status == ScheduleStatus.TERMINATED) {
                schedule.setEndDate(LocalDate.now());
                source.setActive(false);
            }
            if (status == ScheduleStatus.ACTIVE) {
                source.setActive(true);
                generateIncomeLater(schedule.getId());
            }
        }
        auditService.log(user, "UPDATE", "INCOME_SOURCE", source.getId(), source.getName());
        return toView(source, schedule);
    }

    @Transactional
    public void deleteSource(UserEntity user, UUID sourceId) {
        IncomeSource source = sourceRepository.findByIdAndUser_Id(sourceId, user.getId())
                .orElseThrow(() -> ApiException.notFound("Income source not found"));
        transactionRepository.deleteBySource_Id(source.getId());
        scheduleRepository.deleteAll(scheduleRepository.findBySource_Id(source.getId()));
        sourceRepository.delete(source);
        auditService.log(user, "DELETE", "INCOME_SOURCE", sourceId, source.getName());
    }

    @Transactional
    public LedgerRow updateTransaction(UserEntity user, UUID id, TransactionUpdate request) {
        IncomeTransaction tx = transactionRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Income transaction not found"));
        if (tx.getStatus() == IncomeStatus.SKIPPED) {
            throw ApiException.badRequest("This income occurrence was removed");
        }
        tx.setAmount(Money.scale(request.amount()));
        if (request.description() != null && !request.description().isBlank()) {
            tx.setDescription(request.description().trim());
        }
        tx.setNotes(request.notes());
        if (request.scope() == ChangeScope.THIS_ONLY) {
            tx.setOverridden(true);
        } else if (tx.getSchedule() != null) {
            IncomeSchedule schedule = tx.getSchedule();
            schedule.setAmount(tx.getAmount());
            tx.getSource().setDefaultAmount(tx.getAmount());
            LocalDate from = request.scope() == ChangeScope.ALL_FUTURE ? LocalDate.now() : tx.getOccurrenceDate();
            applyFutureAmounts(schedule, from, request.scope());
            tx.setOverridden(false);
        }
        auditService.log(user, "UPDATE", "INCOME_TRANSACTION", tx.getId(), tx.getDescription());
        return row(tx);
    }

    @Transactional
    public LedgerRow confirm(UserEntity user, UUID id) {
        IncomeTransaction tx = transactionRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Income transaction not found"));
        if (tx.getStatus() == IncomeStatus.SKIPPED) {
            throw ApiException.badRequest("This income occurrence was removed");
        }
        tx.setStatus(IncomeStatus.RECEIVED);
        tx.setConfirmedAt(Instant.now());
        auditService.log(user, "CONFIRM", "INCOME_TRANSACTION", tx.getId(), tx.getDescription());
        return row(tx);
    }

    @Transactional
    public void skip(UserEntity user, UUID id) {
        IncomeTransaction tx = transactionRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Income transaction not found"));
        if (tx.getSchedule() == null) {
            transactionRepository.delete(tx);
        } else {
            tx.setStatus(IncomeStatus.SKIPPED);
            tx.setOverridden(true);
        }
        auditService.log(user, "DELETE", "INCOME_TRANSACTION", tx.getId(), tx.getDescription());
    }

    private void applyFutureAmounts(IncomeSchedule schedule, LocalDate from, ChangeScope scope) {
        if (scope == ChangeScope.THIS_ONLY) {
            return;
        }
        transactionRepository.findBySchedule_IdAndOccurrenceDateGreaterThanEqualAndOverriddenFalseAndStatusIn(
                schedule.getId(), from, recurrenceService.openIncomeStatuses()
        ).forEach(item -> item.setAmount(schedule.getAmount()));
    }

    private IncomeSchedule activeSchedule(UUID sourceId) {
        return scheduleRepository.findBySource_Id(sourceId).stream()
                .filter(item -> item.getStatus() != ScheduleStatus.TERMINATED)
                .max(Comparator.comparing(IncomeSchedule::getStartDate))
                .orElse(null);
    }

    private void generateIncomeLater(UUID scheduleId) {
        if (scheduleId == null) {
            return;
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    recurrenceService.generateIncomeById(scheduleId);
                }
            });
        } else {
            recurrenceService.generateIncomeById(scheduleId);
        }
    }

    private IncomeSchedule scheduleFrom(IncomeSource source, IncomeCreateRequest request) {
        IncomeSchedule schedule = new IncomeSchedule();
        schedule.setSource(source);
        schedule.setFrequency(request.frequency());
        schedule.setAmount(Money.scale(request.amount()));
        schedule.setCurrency(source.getCurrency());
        schedule.setStartDate(request.startDate());
        schedule.setEndDate(request.endDate());
        schedule.setStatus(ScheduleStatus.ACTIVE);
        schedule.setAutoConfirm(request.autoConfirm());
        schedule.setDayOfMonth(request.paymentDay() == null ? request.startDate().getDayOfMonth() : request.paymentDay());
        schedule.setSecondDayOfMonth(request.secondPaymentDay());
        schedule.setDayOfWeek(request.dayOfWeek() == null ? request.startDate().getDayOfWeek().getValue() : request.dayOfWeek());
        schedule.setIntervalDays(request.intervalDays());
        if (request.frequency() == Frequency.TWICE_MONTHLY && schedule.getSecondDayOfMonth() == null) {
            int day = schedule.getDayOfMonth();
            schedule.setSecondDayOfMonth(day <= 15 ? Math.min(day + 15, 28) : Math.max(1, day - 15));
        }
        return schedule;
    }

    private IncomeSourceView toView(IncomeSource source, IncomeSchedule schedule) {
        LocalDate next = null;
        if (schedule != null) {
            next = transactionRepository.findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(
                    source.getUser().getId(), LocalDate.now(), LocalDate.now().plusMonths(6)
            ).stream().filter(tx -> tx.getSchedule() != null && tx.getSchedule().getId().equals(schedule.getId())
                    && (tx.getStatus() == IncomeStatus.EXPECTED || tx.getStatus() == IncomeStatus.DUE))
                    .map(IncomeTransaction::getOccurrenceDate).findFirst().orElse(null);
        }
        return new IncomeSourceView(
                source.getId(),
                schedule == null ? null : schedule.getId(),
                source.getName(),
                schedule == null ? source.getDefaultAmount() : schedule.getAmount(),
                source.getCurrency(),
                schedule == null ? null : schedule.getFrequency().name(),
                schedule == null ? "NONE" : schedule.getStatus().name(),
                schedule == null ? null : schedule.getDayOfMonth(),
                schedule == null ? null : schedule.getSecondDayOfMonth(),
                schedule == null ? null : schedule.getDayOfWeek(),
                schedule == null ? null : schedule.getIntervalDays(),
                schedule == null ? null : schedule.getStartDate(),
                schedule == null ? null : schedule.getEndDate(),
                next,
                schedule != null && schedule.isAutoConfirm(),
                source.getNotes()
        );
    }

    private LedgerRow row(IncomeTransaction tx) {
        return new LedgerRow(tx.getId(), "INCOME", tx.getOccurrenceDate(), tx.getDescription(), "Income",
                tx.getAmount(), BigDecimal.ZERO, tx.getStatus().name(), BigDecimal.ZERO, tx.getCurrency(), null,
                tx.getSource() == null ? null : tx.getSource().getId());
    }
}
