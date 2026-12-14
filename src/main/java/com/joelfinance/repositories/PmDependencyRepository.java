package com.joelfinance.repositories;
import com.joelfinance.entities.PmDependency;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;
public interface PmDependencyRepository extends JpaRepository<PmDependency, UUID> {
    List<PmDependency> findByTask_Id(UUID taskId);
    void deleteByTask_IdOrDependsOn_Id(UUID taskId, UUID dependsOnId);
}
