package com.joelfinance.services;

import com.joelfinance.dto.Contracts.NotificationView;
import com.joelfinance.entities.AppNotification;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {
    private final NotificationRepository repository;

    public NotificationService(NotificationRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void notifyOnce(UserEntity user, String type, String entityType, UUID entityId, LocalDate day, String title, String body) {
        if (entityId != null && day != null && repository.existsByUser_IdAndTypeAndEntityIdAndNoticeDate(user.getId(), type, entityId, day)) {
            return;
        }
        AppNotification notification = new AppNotification();
        notification.setUser(user);
        notification.setType(type);
        notification.setEntityType(entityType);
        notification.setEntityId(entityId);
        notification.setNoticeDate(day);
        notification.setTitle(title);
        notification.setBody(body);
        notification.setReadFlag(false);
        repository.save(notification);
    }

    @Transactional(readOnly = true)
    public List<NotificationView> list(UserEntity user) {
        return repository.findTop50ByUser_IdOrderByCreatedAtDesc(user.getId()).stream().map(this::toView).toList();
    }

    @Transactional(readOnly = true)
    public long unread(UserEntity user) {
        return repository.countByUser_IdAndReadFlagFalse(user.getId());
    }

    @Transactional
    public void markRead(UserEntity user, UUID id) {
        AppNotification notification = repository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Notification not found"));
        notification.setReadFlag(true);
    }

    @Transactional
    public void markAllRead(UserEntity user) {
        repository.findTop50ByUser_IdOrderByCreatedAtDesc(user.getId()).forEach(item -> item.setReadFlag(true));
    }

    @Transactional
    public void delete(UserEntity user, UUID id) {
        AppNotification notification = repository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Notification not found"));
        repository.delete(notification);
    }

    private NotificationView toView(AppNotification notification) {
        return new NotificationView(
                notification.getId(),
                notification.getTitle(),
                notification.getBody(),
                notification.getType(),
                notification.isReadFlag(),
                notification.getNoticeDate(),
                notification.getCreatedAt() == null ? null : notification.getCreatedAt().toString()
        );
    }
}
