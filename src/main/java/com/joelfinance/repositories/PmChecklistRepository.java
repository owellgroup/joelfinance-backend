package com.joelfinance.repositories;
import com.joelfinance.entities.PmChecklist;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmChecklistRepository extends JpaRepository<PmChecklist, UUID> {
    List<PmChecklist> findByTask_IdOrderBySortOrderAsc(UUID taskId);
    Optional<PmChecklist> findByIdAndTask_User_Id(UUID id, UUID userId);
}
