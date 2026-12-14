package com.joelfinance.services;

import com.joelfinance.dto.Contracts.AllocationRequest;
import com.joelfinance.dto.Contracts.PocketTxn;
import com.joelfinance.dto.Contracts.PocketView;
import com.joelfinance.dto.Contracts.SpendRequest;
import com.joelfinance.entities.FinanceProfile;
import com.joelfinance.entities.PocketMoneyAllocation;
import com.joelfinance.entities.PocketMoneyTransaction;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.FinanceProfileRepository;
import com.joelfinance.repositories.PocketMoneyAllocationRepository;
import com.joelfinance.repositories.PocketMoneyTransactionRepository;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

@Service
public class PocketMoneyService {
    private final PocketMoneyAllocationRepository allocationRepository;
    private final PocketMoneyTransactionRepository transactionRepository;
    private final FinanceProfileRepository financeProfileRepository;
    private final AuditService auditService;

    public PocketMoneyService(
            PocketMoneyAllocationRepository allocationRepository,
            PocketMoneyTransactionRepository transactionRepository,
            FinanceProfileRepository financeProfileRepository,
            AuditService auditService
    ) {
        this.allocationRepository = allocationRepository;
        this.transactionRepository = transactionRepository;
        this.financeProfileRepository = financeProfileRepository;
        this.auditService = auditService;
    }

    @Transactional
    public PocketView overview(UserEntity user, int year, int month) {
        PocketMoneyAllocation allocation = ensure(user, year, month);
        var txns = transactionRepository.findByAllocation_IdOrderBySpentDateAsc(allocation.getId());
        BigDecimal spent = txns.stream().map(PocketMoneyTransaction::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new PocketView(
                year,
                month,
                allocation.getCurrency(),
                Money.scale(allocation.getAllocatedAmount()),
                Money.scale(spent),
                Money.scale(allocation.getAllocatedAmount().subtract(spent)),
                txns.stream().map(tx -> new PocketTxn(tx.getId(), tx.getSpentDate(), tx.getDescription(), tx.getAmount(), tx.getNotes())).toList()
        );
    }

    @Transactional
    public PocketView allocate(UserEntity user, AllocationRequest request) {
        PocketMoneyAllocation allocation = ensure(user, request.year(), request.month());
        allocation.setAllocatedAmount(Money.scale(request.amount()));
        allocation.setNotes(request.notes());
        allocation.setOverridden(true);
        FinanceProfile profile = financeProfileRepository.findByUser_Id(user.getId()).orElse(null);
        if (profile != null) {
            profile.setPocketMoneyMonthly(allocation.getAllocatedAmount());
        }
        auditService.log(user, "UPDATE", "POCKET_ALLOCATION", allocation.getId(), allocation.getAllocatedAmount().toPlainString());
        return overview(user, request.year(), request.month());
    }

    @Transactional
    public PocketView spend(UserEntity user, SpendRequest request) {
        YearMonth month = YearMonth.from(request.date());
        PocketMoneyAllocation allocation = ensure(user, month.getYear(), month.getMonthValue());
        PocketMoneyTransaction tx = new PocketMoneyTransaction();
        tx.setUser(user);
        tx.setAllocation(allocation);
        tx.setAmount(Money.scale(request.amount()));
        tx.setDescription(request.description().trim());
        tx.setSpentDate(request.date());
        tx.setNotes(request.notes());
        transactionRepository.save(tx);
        auditService.log(user, "CREATE", "POCKET_TRANSACTION", tx.getId(), tx.getDescription());
        return overview(user, month.getYear(), month.getMonthValue());
    }

    @Transactional
    public void deleteSpend(UserEntity user, UUID id) {
        PocketMoneyTransaction tx = transactionRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Pocket money entry not found"));
        transactionRepository.delete(tx);
        auditService.log(user, "DELETE", "POCKET_TRANSACTION", id, tx.getDescription());
    }

    private PocketMoneyAllocation ensure(UserEntity user, int year, int month) {
        return allocationRepository.findByUser_IdAndYearAndMonth(user.getId(), year, month).orElseGet(() -> {
            FinanceProfile profile = financeProfileRepository.findByUser_Id(user.getId()).orElse(null);
            PocketMoneyAllocation allocation = new PocketMoneyAllocation();
            allocation.setUser(user);
            allocation.setYear(year);
            allocation.setMonth(month);
            allocation.setAllocatedAmount(profile == null ? BigDecimal.ZERO : Money.scale(profile.getPocketMoneyMonthly()));
            allocation.setCurrency(profile == null ? "NAD" : profile.getCurrency());
            allocation.setOverridden(false);
            return allocationRepository.save(allocation);
        });
    }
}
