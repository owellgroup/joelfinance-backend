package com.joelfinance.services;

import com.joelfinance.dto.ProjectContracts.NoticeView;
import com.joelfinance.entities.PmMilestone;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.entities.PmNotification;
import com.joelfinance.entities.PmProject;
import com.joelfinance.entities.PmRecurrence;
import com.joelfinance.entities.PmTask;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.repositories.PmMilestoneRepository;
import com.joelfinance.repositories.PmNotificationRepository;
import com.joelfinance.repositories.PmProjectRepository;
import com.joelfinance.repositories.PmRecurrenceRepository;
import com.joelfinance.repositories.PmTaskRepository;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
public class ProjectReminderService {
    private final PmTaskRepository taskRepository;
    private final PmProjectRepository projectRepository;
    private final PmMilestoneRepository milestoneRepository;
    private final PmRecurrenceRepository recurrenceRepository;
    private final PmNotificationRepository notificationRepository;
    private final NotificationService notificationService;
    private final TaskManagementService taskManagementService;

    public ProjectReminderService(
            PmTaskRepository taskRepository,
            PmProjectRepository projectRepository,
            PmMilestoneRepository milestoneRepository,
            PmRecurrenceRepository recurrenceRepository,
            PmNotificationRepository notificationRepository,
            NotificationService notificationService,
            TaskManagementService taskManagementService
    ) {
        this.taskRepository = taskRepository;
        this.projectRepository = projectRepository;
        this.milestoneRepository = milestoneRepository;
        this.recurrenceRepository = recurrenceRepository;
        this.notificationRepository = notificationRepository;
        this.notificationService = notificationService;
        this.taskManagementService = taskManagementService;
    }

    @Scheduled(cron = "0 30 0 * * *")
    @Transactional
    public void remind() {
        LocalDate today = LocalDate.now();
        for (PmTask task : taskRepository.findAll()) {
            if (task.getDueDate() == null || PmSupport.closed(task.getStatus())) {
                continue;
            }
            if (task.getDueDate().equals(today)) {
                notify(task.getUser(), "TASK_DUE", task.getId(), today, "Task due today", task.getTitle() + " is due today.");
            } else if (task.getDueDate().isBefore(today)) {
                notify(task.getUser(), "TASK_OVERDUE", task.getId(), today, "Task overdue", task.getTitle() + " is overdue.");
            } else if (task.getDueDate().equals(today.plusDays(1)) || task.getDueDate().equals(today.plusDays(3)) || task.getDueDate().equals(today.plusDays(7))) {
                notify(task.getUser(), "TASK_SOON", task.getId(), today, "Task deadline approaching", task.getTitle() + " is due " + task.getDueDate() + ".");
            }
        }
        for (PmProject project : projectRepository.findAll()) {
            if (project.getDeadline() != null && !PmSupport.closed(project.getStatus()) && (project.getDeadline().equals(today.plusDays(3)) || project.getDeadline().equals(today))) {
                notify(project.getUser(), "PROJECT_DEADLINE", project.getId(), today, "Project deadline approaching", project.getName() + " is due " + project.getDeadline() + ".");
            }
        }
        for (PmMilestone milestone : milestoneRepository.findAll()) {
            if (milestone.getTargetDate() != null && !"COMPLETED".equals(milestone.getStatus()) && !milestone.getTargetDate().isAfter(today.plusDays(3))) {
                notify(milestone.getProject().getUser(), "MILESTONE_DUE", milestone.getId(), today, "Milestone approaching", milestone.getName() + " is due " + milestone.getTargetDate() + ".");
            }
        }
        for (PmRecurrence schedule : recurrenceRepository.findByStatus("ACTIVE")) {
            if (schedule.getNextDate() != null && !schedule.getNextDate().isAfter(today)) {
                taskManagementService.generateDue(schedule.getUser());
            }
        }
    }

    @Transactional(readOnly = true)
    public java.util.Map<String, Object> list(UserEntity user) {
        java.util.List<NoticeView> items = notificationRepository.findTop50ByUser_IdOrderByCreatedAtDesc(user.getId()).stream()
                .map(item -> new NoticeView(item.getId(), item.getTitle(), item.getBody(), item.getType(), item.isReadFlag(), item.getNoticeDate(),
                        item.getCreatedAt() == null ? null : item.getCreatedAt().toString()))
                .toList();
        return java.util.Map.of("items", items, "unread", notificationRepository.countByUser_IdAndReadFlagFalse(user.getId()));
    }

    @Transactional
    public void read(UserEntity user, java.util.UUID id) {
        var notice = notificationRepository.findByIdAndUser_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Notification not found"));
        notice.setReadFlag(true);
    }

    @Transactional
    public void readAll(UserEntity user) {
        notificationRepository.findTop50ByUser_IdOrderByCreatedAtDesc(user.getId()).forEach(item -> item.setReadFlag(true));
    }

    private void notify(UserEntity user, String type, java.util.UUID entityId, LocalDate day, String title, String body) {
        if (notificationRepository.existsByUser_IdAndTypeAndEntityIdAndNoticeDate(user.getId(), type, entityId, day)) {
            return;
        }
        PmNotification notice = new PmNotification();
        notice.setUser(user);
        notice.setType(type);
        notice.setEntityId(entityId);
        notice.setNoticeDate(day);
        notice.setTitle(title);
        notice.setBody(body);
        notice.setReadFlag(false);
        notificationRepository.save(notice);
        notificationService.notifyOnce(user, type, "PROJECT", entityId, day, title, body);
    }
}
