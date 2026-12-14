package com.joelfinance.repositories;

import com.joelfinance.entities.ExpenseCategory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseCategoryRepository extends JpaRepository<ExpenseCategory, UUID> {
    List<ExpenseCategory> findByUser_IdOrderBySortOrderAscNameAsc(UUID userId);
    Optional<ExpenseCategory> findByIdAndUser_Id(UUID id, UUID userId);
    long countByUser_Id(UUID userId);
    boolean existsByUser_IdAndNameIgnoreCase(UUID userId, String name);
}
