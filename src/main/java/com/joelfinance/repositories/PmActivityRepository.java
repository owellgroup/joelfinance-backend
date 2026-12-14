package com.joelfinance.repositories;
import com.joelfinance.entities.PmActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;
public interface PmActivityRepository extends JpaRepository<PmActivity, UUID> {
    List<PmActivity> findTop100ByProject_IdOrderByCreatedAtDesc(UUID projectId);
    List<PmActivity> findTop30ByUser_IdOrderByCreatedAtDesc(UUID userId);
}
