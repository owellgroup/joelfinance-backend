package com.joelfinance.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ProjectContracts {
    private ProjectContracts() {
    }

    public record CategoryView(UUID id, String name, boolean systemCategory) {
    }

    public record ProjectRequest(
            @NotBlank @Size(max = 160) String name,
            String description,
            UUID categoryId,
            String categoryName,
            String color,
            String icon,
            LocalDate startDate,
            LocalDate deadline,
            @NotBlank String priority,
            @NotBlank String status,
            @DecimalMin("0.00") BigDecimal estimatedBudget,
            @Size(min = 3, max = 3) String currency,
            String notes,
            String objectives,
            List<String> tags
    ) {
    }

    public record ProjectView(
            UUID id,
            String name,
            String description,
            UUID categoryId,
            String category,
            String color,
            String icon,
            LocalDate startDate,
            LocalDate deadline,
            String priority,
            String status,
            BigDecimal estimatedBudget,
            BigDecimal actualSpending,
            BigDecimal remainingBudget,
            BigDecimal utilizationPercent,
            String currency,
            String notes,
            String objectives,
            List<String> tags,
            boolean archived,
            BigDecimal progressPercent,
            int taskCount,
            int completedTasks,
            boolean overdue
    ) {
    }

    public record TaskRequest(
            @NotBlank @Size(max = 200) String title,
            String description,
            UUID projectId,
            String category,
            LocalDate startDate,
            LocalDate dueDate,
            @NotBlank String priority,
            @NotBlank String status,
            Integer estimatedMinutes,
            Integer actualMinutes,
            BigDecimal progressPercent,
            String notes,
            String tags,
            Boolean myDay,
            String frequency,
            Integer dayOfWeek,
            Integer dayOfMonth,
            Integer intervalDays,
            UUID dependsOnId,
            String scope
    ) {
    }

    public record TaskView(
            UUID id,
            UUID projectId,
            String projectName,
            String projectColor,
            String title,
            String description,
            String category,
            LocalDate startDate,
            LocalDate dueDate,
            String priority,
            String status,
            Integer estimatedMinutes,
            int actualMinutes,
            BigDecimal progressPercent,
            String notes,
            String tags,
            boolean myDay,
            String completedAt,
            boolean overdue,
            int subtaskTotal,
            int subtaskDone,
            int checklistTotal,
            int checklistDone,
            boolean hasNotes,
            boolean hasAttachments,
            UUID scheduleId,
            String frequency,
            List<SubtaskView> subtasks,
            List<ChecklistView> checklist,
            List<UUID> dependsOn
    ) {
    }

    public record StatusChange(String status, Boolean acknowledgeDependencies) {
    }

    public record ProgressChange(@DecimalMin("0.00") BigDecimal progressPercent) {
    }

    public record PriorityChange(@NotBlank String priority) {
    }

    public record SubtaskRequest(@NotBlank @Size(max = 200) String title, Boolean completed) {
    }

    public record SubtaskView(UUID id, String title, boolean completed, int sortOrder) {
    }

    public record ChecklistRequest(@NotBlank @Size(max = 200) String label, Boolean done) {
    }

    public record ChecklistView(UUID id, String label, boolean done, int sortOrder) {
    }

    public record MilestoneRequest(@NotBlank @Size(max = 160) String name, String description, LocalDate targetDate, String status, String notes) {
    }

    public record MilestoneView(UUID id, UUID projectId, String name, String description, LocalDate targetDate, String status, LocalDate completedOn, String notes, int linkedTasks) {
    }

    public record ExpenseRequest(
            @NotBlank @Size(max = 200) String description,
            @DecimalMin("0.00") BigDecimal amount,
            @Size(min = 3, max = 3) String currency,
            String category,
            LocalDate transactionDate,
            String paymentMethod,
            String notes,
            Boolean linkToPersonalFinance
    ) {
    }

    public record ExpenseView(
            UUID id,
            String description,
            BigDecimal amount,
            String currency,
            String category,
            LocalDate transactionDate,
            String paymentMethod,
            String notes,
            UUID financeExpenseId
    ) {
    }

    public record NoteRequest(@NotBlank @Size(max = 200) String title, @NotBlank String content, UUID taskId, String tags) {
    }

    public record NoteView(UUID id, UUID taskId, String title, String content, String tags, String createdAt, String updatedAt) {
    }

    public record AttachmentView(UUID id, UUID taskId, String fileName, String contentType, long sizeBytes, String createdAt) {
    }

    public record ActivityView(UUID id, String action, String description, String createdAt, UUID projectId, String projectName, UUID taskId) {
    }

    public record NoticeView(UUID id, String title, String body, String type, boolean read, LocalDate noticeDate, String createdAt) {
    }

    public record CalendarEvent(String type, LocalDate date, String title, UUID projectId, UUID taskId, UUID milestoneId, boolean overdue, String color) {
    }

    public record NamedCount(String name, long count, String color) {
    }

    public record MonthCount(String label, long completed, long overdue) {
    }

    public record DashboardView(
            long totalProjects,
            long activeProjects,
            long completedProjects,
            long onHoldProjects,
            long overdueProjects,
            long totalTasks,
            long completedTasks,
            long pendingTasks,
            List<ProjectView> recentProjects,
            List<TaskView> upcoming,
            List<TaskView> overdue,
            List<TaskView> today,
            List<TaskView> attention,
            List<NamedCount> completion,
            List<NamedCount> taskStatus,
            List<NamedCount> priorities,
            List<ActivityView> activity,
            List<MonthCount> monthly
    ) {
    }

    public record AnalyticsView(
            long totalProjects,
            long completedProjects,
            long activeProjects,
            long onHoldProjects,
            long overdueProjects,
            long totalTasks,
            long completedTasks,
            long pendingTasks,
            long overdueTasks,
            BigDecimal averageCompletion,
            BigDecimal taskCompletionRate,
            BigDecimal budgetUtilization,
            List<MonthCount> completionOverTime,
            List<NamedCount> tasksByStatus,
            List<NamedCount> tasksByPriority,
            List<NamedCount> projectsByCategory,
            List<NamedCount> budgetUse,
            List<NamedCount> overdueVersusCompleted
    ) {
    }

    public record SearchResult(List<ProjectView> projects, List<TaskView> tasks, List<NoteView> notes) {
    }

    public record PageResult<T>(List<T> items, int page, int size, long total) {
    }
}
