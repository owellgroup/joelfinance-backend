package com.joelfinance.repositories;
import com.joelfinance.entities.PmNotification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
public interface PmNotificationRepository extends JpaRepository<PmNotification, UUID> {
    List<PmNotification> findTop50ByUser_IdOrderByCreatedAtDesc(UUID userId);
    long countByUser_IdAndReadFlagFalse(UUID userId);
    Optional<PmNotification> findByIdAndUser_Id(UUID id, UUID userId);
    boolean existsByUser_IdAndTypeAndEntityIdAndNoticeDate(UUID userId, String type, UUID entityId, LocalDate noticeDate);
}
