package com.joelfinance.repositories;

import com.joelfinance.entities.ForexProfitAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ForexProfitAllocationRepository extends JpaRepository<ForexProfitAllocation, UUID> {
    List<ForexProfitAllocation> findByAccount_IdOrderByPeriodEndDesc(UUID accountId);
    Optional<ForexProfitAllocation> findByIdAndAccount_User_Id(UUID id, UUID userId);
    void deleteByAccount_Id(UUID accountId);
}
