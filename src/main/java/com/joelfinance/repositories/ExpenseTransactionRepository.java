package com.joelfinance.repositories;

import com.joelfinance.entities.ExpenseTransaction;
import com.joelfinance.enums.ExpenseStatus;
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

public interface ExpenseTransactionRepository extends JpaRepository<ExpenseTransaction, UUID> {
    boolean existsBySchedule_IdAndOccurrenceDate(UUID scheduleId, LocalDate occurrenceDate);
    Optional<ExpenseTransaction> findByIdAndUser_Id(UUID id, UUID userId);
    List<ExpenseTransaction> findByExpense_IdAndUser_Id(UUID expenseId, UUID userId);
    void deleteByExpense_Id(UUID expenseId);
    List<ExpenseTransaction> findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(UUID userId, LocalDate from, LocalDate to);
    List<ExpenseTransaction> findBySchedule_IdAndOccurrenceDateGreaterThanEqualAndOverriddenFalseAndStatusIn(
            UUID scheduleId, LocalDate from, Collection<ExpenseStatus> statuses);

    @Query("select sum(t.amount) from ExpenseTransaction t where t.user.id = :userId and t.occurrenceDate < :date and t.status = com.joelfinance.enums.ExpenseStatus.PAID")
    BigDecimal sumPaidBefore(@Param("userId") UUID userId, @Param("date") LocalDate date);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpenseTransaction t set t.status = com.joelfinance.enums.ExpenseStatus.DUE where t.status = com.joelfinance.enums.ExpenseStatus.EXPECTED and t.occurrenceDate = :today")
    int markDue(@Param("today") LocalDate today);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update ExpenseTransaction t set t.status = com.joelfinance.enums.ExpenseStatus.OVERDUE where t.status in (com.joelfinance.enums.ExpenseStatus.EXPECTED, com.joelfinance.enums.ExpenseStatus.DUE) and t.occurrenceDate < :today")
    int markOverdue(@Param("today") LocalDate today);
}
