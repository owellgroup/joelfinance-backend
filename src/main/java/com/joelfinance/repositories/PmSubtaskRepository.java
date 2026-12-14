package com.joelfinance.repositories;
import com.joelfinance.entities.PmSubtask;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmSubtaskRepository extends JpaRepository<PmSubtask, UUID> {
    List<PmSubtask> findByTask_IdOrderBySortOrderAsc(UUID taskId);
    Optional<PmSubtask> findByIdAndTask_User_Id(UUID id, UUID userId);
}
