package com.joelfinance.repositories;

import com.joelfinance.entities.ExpenseSchedule;
import com.joelfinance.enums.ScheduleStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExpenseScheduleRepository extends JpaRepository<ExpenseSchedule, UUID> {
    List<ExpenseSchedule> findByStatus(ScheduleStatus status);
    List<ExpenseSchedule> findByExpense_Id(UUID expenseId);
    Optional<ExpenseSchedule> findByIdAndExpense_User_Id(UUID id, UUID userId);
}
