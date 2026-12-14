package com.joelfinance.repositories;
import com.joelfinance.entities.PmRecurrence;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmRecurrenceRepository extends JpaRepository<PmRecurrence, UUID> {
    Optional<PmRecurrence> findByIdAndUser_Id(UUID id, UUID userId);
    List<PmRecurrence> findByStatus(String status);
}
