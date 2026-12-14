package com.joelfinance.repositories;

import com.joelfinance.entities.SavingsGoal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SavingsGoalRepository extends JpaRepository<SavingsGoal, UUID> {
    List<SavingsGoal> findByUser_IdOrderByNameAsc(UUID userId);
    Optional<SavingsGoal> findByIdAndUser_Id(UUID id, UUID userId);
}
