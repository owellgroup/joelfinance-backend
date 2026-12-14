package com.joelfinance.repositories;
import com.joelfinance.entities.PmTask;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmTaskRepository extends JpaRepository<PmTask, UUID> {
    List<PmTask> findByUser_IdOrderByDueDateAsc(UUID userId);
    List<PmTask> findByProject_IdOrderByDueDateAsc(UUID projectId);
    Optional<PmTask> findByIdAndUser_Id(UUID id, UUID userId);
    boolean existsBySchedule_IdAndOccurrenceDate(UUID scheduleId, java.time.LocalDate date);
    List<PmTask> findBySchedule_IdAndDueDateGreaterThanEqualAndStatusNot(UUID scheduleId, java.time.LocalDate date, String status);
}
