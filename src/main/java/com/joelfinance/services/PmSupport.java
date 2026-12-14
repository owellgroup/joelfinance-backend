package com.joelfinance.services;

import com.joelfinance.entities.PmActivity;
import com.joelfinance.entities.PmCategory;
import com.joelfinance.entities.PmProject;
import com.joelfinance.entities.PmTask;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.PmActivityRepository;
import com.joelfinance.repositories.PmCategoryRepository;
import com.joelfinance.repositories.PmProjectRepository;
import com.joelfinance.repositories.PmTaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class PmSupport {
    public static final List<String> CATEGORIES = List.of(
            "Software Development", "Business", "Marketing", "Finance", "Personal", "Research",
            "Website Development", "Mobile Application", "Infrastructure", "Other"
    );
    public static final Set<String> PROJECT_STATUSES = Set.of(
            "PLANNING", "NOT_STARTED", "ACTIVE", "IN_PROGRESS", "ON_HOLD", "UNDER_REVIEW", "COMPLETED", "CANCELLED", "ARCHIVED"
    );
    public static final Set<String> PROJECT_PRIORITIES = Set.of("LOW", "MEDIUM", "HIGH", "URGENT", "CRITICAL");
    public static final Set<String> TASK_STATUSES = Set.of(
            "BACKLOG", "TODO", "PLANNED", "IN_PROGRESS", "IN_REVIEW", "BLOCKED", "ON_HOLD", "COMPLETED", "CANCELLED"
    );
    public static final Set<String> TASK_PRIORITIES = Set.of("LOW", "NORMAL", "MEDIUM", "HIGH", "URGENT", "CRITICAL");
    public static final Set<String> FREQUENCIES = Set.of("DAILY", "WEEKLY", "BIWEEKLY", "MONTHLY", "YEARLY", "CUSTOM");

    private final PmProjectRepository projectRepository;
    private final PmTaskRepository taskRepository;
    private final PmCategoryRepository categoryRepository;
    private final PmActivityRepository activityRepository;

    public PmSupport(PmProjectRepository projectRepository, PmTaskRepository taskRepository, PmCategoryRepository categoryRepository, PmActivityRepository activityRepository) {
        this.projectRepository = projectRepository;
        this.taskRepository = taskRepository;
        this.categoryRepository = categoryRepository;
        this.activityRepository = activityRepository;
    }

    @Transactional
    public void ensureCategories(UserEntity user) {
        if (categoryRepository.countByUser_Id(user.getId()) > 0) {
            return;
        }
        for (String name : CATEGORIES) {
            PmCategory category = new PmCategory();
            category.setUser(user);
            category.setName(name);
            category.setSystemCategory(true);
            categoryRepository.save(category);
        }
    }

    public PmProject project(UserEntity user, UUID id) {
        return projectRepository.findByIdAndUser_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Project not found"));
    }

    public PmTask task(UserEntity user, UUID id) {
        return taskRepository.findByIdAndUser_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Task not found"));
    }

    public void activity(UserEntity user, PmProject project, UUID taskId, String action, String description) {
        PmActivity activity = new PmActivity();
        activity.setUser(user);
        activity.setProject(project);
        activity.setTaskId(taskId);
        activity.setAction(action);
        activity.setDescription(clip(description, 500));
        activityRepository.save(activity);
    }

    public static String code(String value, Set<String> allowed, String label) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(label + " is required");
        }
        String code = value.trim().toUpperCase().replace(' ', '_');
        if (!allowed.contains(code)) {
            throw ApiException.badRequest("Unknown " + label);
        }
        return code;
    }

    public static boolean closed(String status) {
        return "COMPLETED".equals(status) || "CANCELLED".equals(status) || "ARCHIVED".equals(status);
    }

    public static boolean overdue(LocalDate due, String status) {
        return due != null && due.isBefore(LocalDate.now()) && !closed(status);
    }

    public static String clip(String value, int max) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }

    public static String blankToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }
}
