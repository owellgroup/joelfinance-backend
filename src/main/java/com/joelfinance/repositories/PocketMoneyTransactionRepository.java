package com.joelfinance.repositories;

import com.joelfinance.entities.PocketMoneyTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PocketMoneyTransactionRepository extends JpaRepository<PocketMoneyTransaction, UUID> {
    List<PocketMoneyTransaction> findByAllocation_IdOrderBySpentDateAsc(UUID allocationId);
    List<PocketMoneyTransaction> findByUser_IdAndSpentDateBetweenOrderBySpentDateAsc(UUID userId, LocalDate from, LocalDate to);
    Optional<PocketMoneyTransaction> findByIdAndUser_Id(UUID id, UUID userId);

    @Query("select sum(t.amount) from PocketMoneyTransaction t where t.user.id = :userId and t.spentDate < :date")
    BigDecimal sumSpentBefore(@Param("userId") UUID userId, @Param("date") LocalDate date);
}
