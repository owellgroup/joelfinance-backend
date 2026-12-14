package com.joelfinance.repositories;

import com.joelfinance.entities.FinanceProfile;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface FinanceProfileRepository extends JpaRepository<FinanceProfile, UUID> {
    Optional<FinanceProfile> findByUser_Id(UUID userId);
}
