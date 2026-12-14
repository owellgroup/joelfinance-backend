package com.joelfinance.repositories;

import com.joelfinance.entities.IncomeSource;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IncomeSourceRepository extends JpaRepository<IncomeSource, UUID> {
    List<IncomeSource> findByUser_IdOrderByNameAsc(UUID userId);
    Optional<IncomeSource> findByIdAndUser_Id(UUID id, UUID userId);
    Optional<IncomeSource> findByUser_IdAndNameIgnoreCase(UUID userId, String name);
}
