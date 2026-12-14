package com.joelfinance.repositories;

import com.joelfinance.entities.AppNotification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<AppNotification, UUID> {
    List<AppNotification> findTop50ByUser_IdOrderByCreatedAtDesc(UUID userId);
    Optional<AppNotification> findByIdAndUser_Id(UUID id, UUID userId);
    boolean existsByUser_IdAndTypeAndEntityIdAndNoticeDate(UUID userId, String type, UUID entityId, LocalDate noticeDate);
    long countByUser_IdAndReadFlagFalse(UUID userId);
}
