package com.joelfinance.repositories;

import com.joelfinance.entities.ForexTarget;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ForexTargetRepository extends JpaRepository<ForexTarget, UUID> {
    List<ForexTarget> findByAccount_IdOrderByEffectiveFromDesc(UUID accountId);
    void deleteByAccount_Id(UUID accountId);
}
