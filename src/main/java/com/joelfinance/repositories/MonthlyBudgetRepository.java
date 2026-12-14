package com.joelfinance.repositories;

import com.joelfinance.entities.MonthlyBudget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MonthlyBudgetRepository extends JpaRepository<MonthlyBudget, UUID> {
    List<MonthlyBudget> findByUser_IdAndYearAndMonth(UUID userId, int year, int month);
    Optional<MonthlyBudget> findByIdAndUser_Id(UUID id, UUID userId);
    Optional<MonthlyBudget> findByUser_IdAndCategory_IdAndYearAndMonth(UUID userId, UUID categoryId, int year, int month);
}
