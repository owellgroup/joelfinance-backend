package com.joelfinance.repositories;
import com.joelfinance.entities.PmProject;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmProjectRepository extends JpaRepository<PmProject, UUID> {
    List<PmProject> findByUser_IdOrderByUpdatedAtDesc(UUID userId);
    Optional<PmProject> findByIdAndUser_Id(UUID id, UUID userId);
    long countByCategory_Id(UUID categoryId);
}
