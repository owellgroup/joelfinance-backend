package com.joelfinance.repositories;

import com.joelfinance.entities.FinancialMonthlySummary;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface FinancialMonthlySummaryRepository extends JpaRepository<FinancialMonthlySummary, UUID> {
    Optional<FinancialMonthlySummary> findByUser_IdAndYearAndMonth(UUID userId, int year, int month);
}
