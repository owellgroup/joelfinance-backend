package com.joelfinance.repositories;

import com.joelfinance.entities.IncomeSchedule;
import com.joelfinance.enums.ScheduleStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IncomeScheduleRepository extends JpaRepository<IncomeSchedule, UUID> {
    List<IncomeSchedule> findByStatus(ScheduleStatus status);
    List<IncomeSchedule> findBySource_Id(UUID sourceId);
    Optional<IncomeSchedule> findByIdAndSource_User_Id(UUID id, UUID userId);
    List<IncomeSchedule> findBySource_User_Id(UUID userId);
}
