package com.joelfinance.repositories;

import com.joelfinance.entities.SavingsContribution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface SavingsContributionRepository extends JpaRepository<SavingsContribution, UUID> {
    List<SavingsContribution> findByGoal_IdOrderByContributionDateAsc(UUID goalId);
    List<SavingsContribution> findByUser_IdAndContributionDateBetween(UUID userId, LocalDate from, LocalDate to);

    @Query("select sum(c.amount) from SavingsContribution c where c.goal.id = :goalId and c.confirmed = true")
    BigDecimal sumConfirmed(@Param("goalId") UUID goalId);

    @Query("select sum(c.amount) from SavingsContribution c where c.user.id = :userId and c.confirmed = true and c.contributionDate < :date")
    BigDecimal sumConfirmedBefore(@Param("userId") UUID userId, @Param("date") LocalDate date);
}
