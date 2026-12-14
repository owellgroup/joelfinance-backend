package com.joelfinance.repositories;
import com.joelfinance.entities.PmTagLink;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;
public interface PmTagLinkRepository extends JpaRepository<PmTagLink, UUID> {
    List<PmTagLink> findByProject_Id(UUID projectId);
    void deleteByProject_Id(UUID projectId);
}
