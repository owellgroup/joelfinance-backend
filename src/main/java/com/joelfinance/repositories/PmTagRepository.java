package com.joelfinance.repositories;
import com.joelfinance.entities.PmTag;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;
public interface PmTagRepository extends JpaRepository<PmTag, UUID> {
    Optional<PmTag> findByUser_IdAndNameIgnoreCase(UUID userId, String name);
}
