package com.joelfinance.repositories;

import com.joelfinance.entities.ForexTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ForexTransactionRepository extends JpaRepository<ForexTransaction, UUID> {
    List<ForexTransaction> findByAccount_IdAndTxnDateBetweenOrderByTxnDateDesc(UUID accountId, LocalDate from, LocalDate to);
    List<ForexTransaction> findByJournal_Id(UUID journalId);
    void deleteByJournal_Id(UUID journalId);
    List<ForexTransaction> findByAccount_Id(UUID accountId);
    void deleteByAccount_Id(UUID accountId);
}
