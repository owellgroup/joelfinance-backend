package com.joelfinance.repositories;
import com.joelfinance.entities.PmExpense;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmExpenseRepository extends JpaRepository<PmExpense, UUID> {
    List<PmExpense> findByProject_IdOrderByTransactionDateDesc(UUID projectId);
    Optional<PmExpense> findByIdAndProject_User_Id(UUID id, UUID userId);
    List<PmExpense> findByProject_User_Id(UUID userId);
    List<PmExpense> findByFinanceExpenseId(UUID financeExpenseId);
}
