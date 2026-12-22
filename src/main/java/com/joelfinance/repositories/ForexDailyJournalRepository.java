package com.joelfinance.repositories;

import com.joelfinance.entities.ForexDailyJournal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ForexDailyJournalRepository extends JpaRepository<ForexDailyJournal, UUID> {
    List<ForexDailyJournal> findByAccount_IdOrderByJournalDateAsc(UUID accountId);
    List<ForexDailyJournal> findByAccount_IdAndJournalDateBetweenOrderByJournalDateAsc(UUID accountId, LocalDate from, LocalDate to);
    Optional<ForexDailyJournal> findByAccount_IdAndJournalDate(UUID accountId, LocalDate date);
    Optional<ForexDailyJournal> findByIdAndAccount_User_Id(UUID id, UUID userId);
    Optional<ForexDailyJournal> findFirstByAccount_IdAndJournalDateLessThanOrderByJournalDateDesc(UUID accountId, LocalDate date);
    boolean existsByAccount_IdAndJournalDate(UUID accountId, LocalDate date);
    void deleteByAccount_Id(UUID accountId);
}
