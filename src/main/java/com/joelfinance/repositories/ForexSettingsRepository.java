package com.joelfinance.repositories;

import com.joelfinance.entities.ForexSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ForexSettingsRepository extends JpaRepository<ForexSettings, UUID> {
    Optional<ForexSettings> findByAccount_Id(UUID accountId);
    void deleteByAccount_Id(UUID accountId);
}
