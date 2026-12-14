package com.joelfinance.repositories;

import com.joelfinance.entities.RevokedToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface RevokedTokenRepository extends JpaRepository<RevokedToken, UUID> {
    boolean existsByJti(String jti);
    void deleteByExpiresAtBefore(Instant instant);
}
