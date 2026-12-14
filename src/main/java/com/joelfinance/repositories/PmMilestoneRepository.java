package com.joelfinance.repositories;
import com.joelfinance.entities.PmMilestone;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmMilestoneRepository extends JpaRepository<PmMilestone, UUID> {
    List<PmMilestone> findByProject_IdOrderByTargetDateAsc(UUID projectId);
    Optional<PmMilestone> findByIdAndProject_User_Id(UUID id, UUID userId);
    List<PmMilestone> findByProject_User_Id(UUID userId);
}
