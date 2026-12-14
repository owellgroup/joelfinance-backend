package com.joelfinance.repositories;
import com.joelfinance.entities.PmAttachment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmAttachmentRepository extends JpaRepository<PmAttachment, UUID> {
    List<PmAttachment> findByProject_IdOrderByCreatedAtDesc(UUID projectId);
    Optional<PmAttachment> findByIdAndProject_User_Id(UUID id, UUID userId);
    long countByTask_Id(UUID taskId);
}
