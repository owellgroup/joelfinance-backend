package com.joelfinance.repositories;

import com.joelfinance.entities.ForexProjectionScenario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ForexProjectionScenarioRepository extends JpaRepository<ForexProjectionScenario, UUID> {
    List<ForexProjectionScenario> findByAccount_IdOrderByCreatedAtDesc(UUID accountId);
    Optional<ForexProjectionScenario> findByIdAndAccount_User_Id(UUID id, UUID userId);
    void deleteByAccount_Id(UUID accountId);
}
