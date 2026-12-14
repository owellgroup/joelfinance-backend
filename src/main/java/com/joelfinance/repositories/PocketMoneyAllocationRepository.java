package com.joelfinance.repositories;

import com.joelfinance.entities.PocketMoneyAllocation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PocketMoneyAllocationRepository extends JpaRepository<PocketMoneyAllocation, UUID> {
    Optional<PocketMoneyAllocation> findByUser_IdAndYearAndMonth(UUID userId, int year, int month);
    List<PocketMoneyAllocation> findByUser_IdAndYear(UUID userId, int year);
}
