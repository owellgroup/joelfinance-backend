package com.joelfinance.repositories;

import com.joelfinance.entities.IncomeTransaction;
import com.joelfinance.enums.IncomeStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IncomeTransactionRepository extends JpaRepository<IncomeTransaction, UUID> {
    boolean existsBySchedule_IdAndOccurrenceDate(UUID scheduleId, LocalDate occurrenceDate);
    Optional<IncomeTransaction> findByIdAndUser_Id(UUID id, UUID userId);
    List<IncomeTransaction> findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(UUID userId, LocalDate from, LocalDate to);
    List<IncomeTransaction> findBySchedule_IdAndOccurrenceDateGreaterThanEqualAndOverriddenFalseAndStatusIn(
            UUID scheduleId, LocalDate from, Collection<IncomeStatus> statuses);
    List<IncomeTransaction> findBySource_Id(UUID sourceId);
    void deleteBySource_Id(UUID sourceId);

    @Query("select sum(t.amount) from IncomeTransaction t where t.user.id = :userId and t.occurrenceDate < :date and t.status = com.joelfinance.enums.IncomeStatus.RECEIVED")
    BigDecimal sumReceivedBefore(@Param("userId") UUID userId, @Param("date") LocalDate date);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update IncomeTransaction t set t.status = com.joelfinance.enums.IncomeStatus.DUE where t.status = com.joelfinance.enums.IncomeStatus.EXPECTED and t.occurrenceDate <= :today")
    int markDue(@Param("today") LocalDate today);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update IncomeTransaction t set t.status = com.joelfinance.enums.IncomeStatus.RECEIVED, t.confirmedAt = CURRENT_TIMESTAMP where t.occurrenceDate <= :today and t.status in (com.joelfinance.enums.IncomeStatus.EXPECTED, com.joelfinance.enums.IncomeStatus.DUE) and t.schedule.autoConfirm = true and t.overridden = false")
    int autoConfirm(@Param("today") LocalDate today);
}
