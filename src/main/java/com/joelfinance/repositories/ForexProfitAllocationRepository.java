package com.joelfinance.repositories;

import com.joelfinance.entities.ForexProfitAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ForexProfitAllocationRepository extends JpaRepository<ForexProfitAllocation, UUID> {
    List<ForexProfitAllocation> findByAccount_IdOrderByPeriodEndDesc(UUID accountId);
}
