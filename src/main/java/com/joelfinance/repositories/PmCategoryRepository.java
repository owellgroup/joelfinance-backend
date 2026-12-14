package com.joelfinance.repositories;
import com.joelfinance.entities.PmCategory;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmCategoryRepository extends JpaRepository<PmCategory, UUID> {
    List<PmCategory> findByUser_IdOrderByNameAsc(UUID userId);
    Optional<PmCategory> findByIdAndUser_Id(UUID id, UUID userId);
    Optional<PmCategory> findByUser_IdAndNameIgnoreCase(UUID userId, String name);
    long countByUser_Id(UUID userId);
}
