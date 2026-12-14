package com.joelfinance.services;

import com.joelfinance.dto.Contracts.ForexTxnView;
import com.joelfinance.dto.Contracts.JournalRequest;
import com.joelfinance.dto.Contracts.JournalView;
import com.joelfinance.entities.ForexAccount;
import com.joelfinance.entities.ForexDailyJournal;
import com.joelfinance.entities.ForexMilestone;
import com.joelfinance.entities.ForexSettings;
import com.joelfinance.entities.ForexTransaction;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.enums.ForexTxnType;
import com.joelfinance.enums.GrowthMethod;
import com.joelfinance.enums.TargetStatus;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.ForexAccountRepository;
import com.joelfinance.repositories.ForexDailyJournalRepository;
import com.joelfinance.repositories.ForexMilestoneRepository;
import com.joelfinance.repositories.ForexSettingsRepository;
import com.joelfinance.repositories.ForexTransactionRepository;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class ForexJournalService {
    private final ForexAccountRepository accountRepository;
    private final ForexSettingsRepository settingsRepository;
    private final ForexDailyJournalRepository journalRepository;
    private final ForexTransactionRepository transactionRepository;
    private final ForexMilestoneRepository milestoneRepository;
    private final AuditService auditService;

    public ForexJournalService(
            ForexAccountRepository accountRepository,
            ForexSettingsRepository settingsRepository,
            ForexDailyJournalRepository journalRepository,
            ForexTransactionRepository transactionRepository,
            ForexMilestoneRepository milestoneRepository,
            AuditService auditService
    ) {
        this.accountRepository = accountRepository;
        this.settingsRepository = settingsRepository;
        this.journalRepository = journalRepository;
        this.transactionRepository = transactionRepository;
        this.milestoneRepository = milestoneRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<JournalView> list(UserEntity user, UUID accountId, LocalDate from, LocalDate to) {
        ForexAccount account = owned(user, accountId);
        return journalRepository.findByAccount_IdAndJournalDateBetweenOrderByJournalDateAsc(account.getId(), from, to)
                .stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public BigDecimal openingFor(UserEntity user, UUID accountId, LocalDate date) {
        ForexAccount account = owned(user, accountId);
        return journalRepository.findFirstByAccount_IdAndJournalDateLessThanOrderByJournalDateDesc(account.getId(), date)
                .map(ForexDailyJournal::getClosingBalance)
                .orElse(account.getStartingBalance());
    }

    @Transactional
    public JournalView create(UserEntity user, JournalRequest request) {
        ForexAccount account = owned(user, request.accountId());
        if (journalRepository.existsByAccount_IdAndJournalDate(account.getId(), request.date())) {
            throw ApiException.conflict("A journal entry already exists for that date. Edit it instead.");
        }
        if (request.date().isBefore(account.getStartingDate())) {
            throw ApiException.badRequest("The journal date cannot be before the account starting date");
        }
        ForexDailyJournal journal = new ForexDailyJournal();
        journal.setAccount(account);
        journal.setJournalDate(request.date());
        apply(journal, request);
        journalRepository.save(journal);
        rebuild(account);
        auditService.log(user, "CREATE", "FOREX_JOURNAL", journal.getId(), request.date().toString());
        return toView(journalRepository.findByAccount_IdAndJournalDate(account.getId(), request.date()).orElseThrow());
    }

    @Transactional
    public JournalView update(UserEntity user, UUID id, JournalRequest request) {
        ForexDailyJournal journal = journalRepository.findByIdAndAccount_User_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Journal entry not found"));
        if (!journal.getJournalDate().equals(request.date())) {
            throw ApiException.badRequest("Create a new entry to record a different date");
        }
        apply(journal, request);
        rebuild(journal.getAccount());
        auditService.log(user, "UPDATE", "FOREX_JOURNAL", journal.getId(), journal.getJournalDate().toString());
        return toView(journal);
    }

    @Transactional
    public void delete(UserEntity user, UUID id) {
        ForexDailyJournal journal = journalRepository.findByIdAndAccount_User_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Journal entry not found"));
        ForexAccount account = journal.getAccount();
        transactionRepository.deleteByJournal_Id(journal.getId());
        journalRepository.delete(journal);
        journalRepository.flush();
        rebuild(account);
        auditService.log(user, "DELETE", "FOREX_JOURNAL", id, journal.getJournalDate().toString());
    }

    @Transactional
    public JournalView addCash(UserEntity user, UUID accountId, LocalDate date, ForexTxnType type, BigDecimal amount, String notes, String transferRef) {
        ForexAccount account = owned(user, accountId);
        if (date.isBefore(account.getStartingDate())) {
            throw ApiException.badRequest("The date cannot be before the account starting date");
        }
        ForexDailyJournal journal = journalRepository.findByAccount_IdAndJournalDate(account.getId(), date).orElseGet(() -> {
            ForexDailyJournal created = new ForexDailyJournal();
            created.setAccount(account);
            created.setJournalDate(date);
            created.setProfit(BigDecimal.ZERO);
            created.setLoss(BigDecimal.ZERO);
            created.setFees(BigDecimal.ZERO);
            created.setDeposits(BigDecimal.ZERO);
            created.setWithdrawals(BigDecimal.ZERO);
            created.setAdjustments(BigDecimal.ZERO);
            created.setOpeningBalance(BigDecimal.ZERO);
            created.setNetResult(BigDecimal.ZERO);
            created.setClosingBalance(BigDecimal.ZERO);
            created.setDailyTarget(BigDecimal.ZERO);
            created.setTargetStatus(TargetStatus.NO_ENTRY);
            return journalRepository.save(created);
        });
        BigDecimal value = Money.scale(amount);
        switch (type) {
            case DEPOSIT -> journal.setDeposits(journal.getDeposits().add(value));
            case WITHDRAWAL, PERSONAL_TRANSFER -> journal.setWithdrawals(journal.getWithdrawals().add(value));
            case FEE -> journal.setFees(journal.getFees().add(value));
            case ADJUSTMENT -> journal.setAdjustments(journal.getAdjustments().add(value));
            case PROFIT -> journal.setProfit(journal.getProfit().add(value));
            case LOSS -> journal.setLoss(journal.getLoss().add(value));
        }
        String combined = notes == null ? "" : notes.trim();
        if (transferRef != null) {
            combined = (combined + " Transfer " + transferRef).trim();
        }
        if (!combined.isBlank()) {
            journal.setNotes(combined);
        }
        rebuild(account);
        return toView(journal);
    }

    @Transactional(readOnly = true)
    public List<ForexTxnView> transactions(UserEntity user, UUID accountId, LocalDate from, LocalDate to) {
        owned(user, accountId);
        return transactionRepository.findByAccount_IdAndTxnDateBetweenOrderByTxnDateDesc(accountId, from, to).stream()
                .map(tx -> new ForexTxnView(tx.getId(), tx.getTxnDate(), tx.getTxnType().name(), tx.getAmount(), tx.getNotes(), tx.getTransferRef()))
                .toList();
    }

    public void rebuild(ForexAccount account) {
        ForexSettings settings = settingsRepository.findByAccount_Id(account.getId()).orElseThrow();
        List<ForexDailyJournal> journals = journalRepository.findByAccount_IdOrderByJournalDateAsc(account.getId());
        BigDecimal opening = Money.scale(account.getStartingBalance());
        for (ForexDailyJournal journal : journals) {
            journal.setOpeningBalance(opening);
            BigDecimal net = Money.scale(journal.getProfit().subtract(journal.getLoss()).subtract(journal.getFees()).add(journal.getAdjustments()));
            journal.setNetResult(net);
            journal.setClosingBalance(Money.scale(opening.add(net).add(journal.getDeposits()).subtract(journal.getWithdrawals())));
            journal.setDailyTarget(dailyTarget(settings, opening));
            journal.setTargetStatus(status(journal, settings));
            opening = journal.getClosingBalance();
            replaceLines(journal);
        }
        refreshMilestones(account, journals);
    }

    private void replaceLines(ForexDailyJournal journal) {
        if (journal.getId() == null) {
            return;
        }
        transactionRepository.deleteByJournal_Id(journal.getId());
        addLine(journal, ForexTxnType.PROFIT, journal.getProfit());
        addLine(journal, ForexTxnType.LOSS, journal.getLoss());
        addLine(journal, ForexTxnType.FEE, journal.getFees());
        addLine(journal, ForexTxnType.DEPOSIT, journal.getDeposits());
        addLine(journal, ForexTxnType.WITHDRAWAL, journal.getWithdrawals());
        if (journal.getAdjustments().compareTo(BigDecimal.ZERO) != 0) {
            addLine(journal, ForexTxnType.ADJUSTMENT, journal.getAdjustments().abs());
        }
    }

    private void addLine(ForexDailyJournal journal, ForexTxnType type, BigDecimal amount) {
        if (amount == null || amount.compareTo(BigDecimal.ZERO) == 0) {
            return;
        }
        ForexTransaction txn = new ForexTransaction();
        txn.setAccount(journal.getAccount());
        txn.setJournal(journal);
        txn.setTxnType(type);
        txn.setAmount(Money.scale(amount));
        txn.setTxnDate(journal.getJournalDate());
        txn.setNotes(journal.getNotes());
        transactionRepository.save(txn);
    }

    private void refreshMilestones(ForexAccount account, List<ForexDailyJournal> journals) {
        for (ForexMilestone milestone : milestoneRepository.findByAccount_IdOrderBySortOrderAscTargetAmountAsc(account.getId())) {
            LocalDate achieved = null;
            if (account.getStartingBalance().compareTo(milestone.getTargetAmount()) >= 0) {
                achieved = account.getStartingDate();
            } else {
                for (ForexDailyJournal journal : journals) {
                    if (journal.getClosingBalance().compareTo(milestone.getTargetAmount()) >= 0) {
                        achieved = journal.getJournalDate();
                        break;
                    }
                }
            }
            milestone.setAchieved(achieved != null);
            milestone.setAchievedDate(achieved);
        }
    }

    private BigDecimal dailyTarget(ForexSettings settings, BigDecimal opening) {
        if (settings.getGrowthMethod() == GrowthMethod.COMPOUND) {
            return Money.scale(opening.multiply(settings.getDailyGrowthPercent()).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP));
        }
        return Money.scale(settings.getDailyProfitTarget());
    }

    private TargetStatus status(ForexDailyJournal journal, ForexSettings settings) {
        if (settings.getDailyMaxLoss().compareTo(BigDecimal.ZERO) > 0
                && journal.getLoss().compareTo(settings.getDailyMaxLoss()) >= 0) {
            return TargetStatus.LOSS_LIMIT;
        }
        if (journal.getDailyTarget().compareTo(BigDecimal.ZERO) > 0
                && journal.getNetResult().compareTo(journal.getDailyTarget()) >= 0) {
            return TargetStatus.ACHIEVED;
        }
        if (journal.getNetResult().compareTo(BigDecimal.ZERO) == 0) {
            return TargetStatus.FLAT;
        }
        return TargetStatus.IN_PROGRESS;
    }

    private void apply(ForexDailyJournal journal, JournalRequest request) {
        journal.setProfit(Money.scale(nz(request.profit())));
        journal.setLoss(Money.scale(nz(request.loss())));
        journal.setFees(Money.scale(nz(request.fees())));
        journal.setDeposits(Money.scale(nz(request.deposits())));
        journal.setWithdrawals(Money.scale(nz(request.withdrawals())));
        journal.setAdjustments(Money.scale(request.adjustments() == null ? BigDecimal.ZERO : request.adjustments()));
        journal.setNotes(request.notes());
        journal.setOpeningBalance(BigDecimal.ZERO);
        journal.setNetResult(BigDecimal.ZERO);
        journal.setClosingBalance(BigDecimal.ZERO);
        journal.setDailyTarget(BigDecimal.ZERO);
        journal.setTargetStatus(TargetStatus.NO_ENTRY);
    }

    private ForexAccount owned(UserEntity user, UUID accountId) {
        return accountRepository.findByIdAndUser_Id(accountId, user.getId())
                .orElseThrow(() -> ApiException.notFound("Forex account not found"));
    }

    private JournalView toView(ForexDailyJournal journal) {
        ForexSettings settings = settingsRepository.findByAccount_Id(journal.getAccount().getId()).orElseThrow();
        boolean limit = journal.getTargetStatus() == TargetStatus.LOSS_LIMIT
                || (settings.getDailyMaxLoss().compareTo(BigDecimal.ZERO) > 0 && journal.getLoss().compareTo(settings.getDailyMaxLoss()) >= 0);
        return new JournalView(
                journal.getId(), journal.getJournalDate(), journal.getOpeningBalance(), journal.getProfit(), journal.getLoss(),
                journal.getFees(), journal.getDeposits(), journal.getWithdrawals(), journal.getAdjustments(),
                journal.getNetResult(), journal.getClosingBalance(), journal.getDailyTarget(), journal.getTargetStatus().name(),
                limit, journal.getNotes()
        );
    }

    private BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
