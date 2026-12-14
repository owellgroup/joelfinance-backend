package com.joelfinance.repositories;

import com.joelfinance.entities.ForexAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ForexAccountRepository extends JpaRepository<ForexAccount, UUID> {
    List<ForexAccount> findByUser_IdOrderByCreatedAtAsc(UUID userId);
    Optional<ForexAccount> findByIdAndUser_Id(UUID id, UUID userId);
}
