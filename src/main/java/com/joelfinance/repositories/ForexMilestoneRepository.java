package com.joelfinance.repositories;

import com.joelfinance.entities.ForexMilestone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ForexMilestoneRepository extends JpaRepository<ForexMilestone, UUID> {
    List<ForexMilestone> findByAccount_IdOrderBySortOrderAscTargetAmountAsc(UUID accountId);
    Optional<ForexMilestone> findByIdAndAccount_User_Id(UUID id, UUID userId);
    void deleteByAccount_Id(UUID accountId);
}
