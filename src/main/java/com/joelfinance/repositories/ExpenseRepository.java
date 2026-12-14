package com.joelfinance.repositories;

import com.joelfinance.entities.Expense;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseRepository extends JpaRepository<Expense, UUID> {
    List<Expense> findByUser_IdOrderByNameAsc(UUID userId);
    Optional<Expense> findByIdAndUser_Id(UUID id, UUID userId);
    long countByCategory_Id(UUID categoryId);
}
