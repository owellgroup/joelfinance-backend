package com.joelfinance.services;

import com.joelfinance.dto.Contracts.ReportTable;
import com.joelfinance.dto.ProjectContracts.ChecklistRequest;
import com.joelfinance.dto.ProjectContracts.ChecklistView;
import com.joelfinance.dto.ProjectContracts.PageResult;
import com.joelfinance.dto.ProjectContracts.PriorityChange;
import com.joelfinance.dto.ProjectContracts.ProgressChange;
import com.joelfinance.dto.ProjectContracts.StatusChange;
import com.joelfinance.dto.ProjectContracts.SubtaskRequest;
import com.joelfinance.dto.ProjectContracts.SubtaskView;
import com.joelfinance.dto.ProjectContracts.TaskRequest;
import com.joelfinance.dto.ProjectContracts.TaskView;
import com.joelfinance.entities.PmChecklist;
import com.joelfinance.entities.PmDependency;
import com.joelfinance.entities.PmProject;
import com.joelfinance.entities.PmRecurrence;
import com.joelfinance.entities.PmSubtask;
import com.joelfinance.entities.PmTask;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.PmAttachmentRepository;
import com.joelfinance.repositories.PmChecklistRepository;
import com.joelfinance.repositories.PmDependencyRepository;
import com.joelfinance.repositories.PmRecurrenceRepository;
import com.joelfinance.repositories.PmSubtaskRepository;
import com.joelfinance.repositories.PmTaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class TaskManagementService {
    private final PmSupport support;
    private final PmTaskRepository taskRepository;
    private final PmSubtaskRepository subtaskRepository;
    private final PmChecklistRepository checklistRepository;
    private final PmDependencyRepository dependencyRepository;
    private final PmRecurrenceRepository recurrenceRepository;
    private final PmAttachmentRepository attachmentRepository;
    private final NotificationService notificationService;

    public TaskManagementService(
            PmSupport support,
            PmTaskRepository taskRepository,
            PmSubtaskRepository subtaskRepository,
            PmChecklistRepository checklistRepository,
            PmDependencyRepository dependencyRepository,
            PmRecurrenceRepository recurrenceRepository,
            PmAttachmentRepository attachmentRepository,
            NotificationService notificationService
    ) {
        this.support = support;
        this.taskRepository = taskRepository;
        this.subtaskRepository = subtaskRepository;
        this.checklistRepository = checklistRepository;
        this.dependencyRepository = dependencyRepository;
        this.recurrenceRepository = recurrenceRepository;
        this.attachmentRepository = attachmentRepository;
        this.notificationService = notificationService;
    }

    @Transactional(readOnly = true)
    public PageResult<TaskView> list(UserEntity user, UUID projectId, String status, String priority, String q, String bucket, LocalDate from, LocalDate to, int page, int size) {
        List<TaskView> rows = taskRepository.findByUser_IdOrderByDueDateAsc(user.getId()).stream()
                .filter(task -> projectId == null || (task.getProject() != null && projectId.equals(task.getProject().getId())))
                .filter(task -> status == null || status.isBlank() || task.getStatus().equalsIgnoreCase(status))
                .filter(task -> priority == null || priority.isBlank() || task.getPriority().equalsIgnoreCase(priority))
                .filter(task -> matches(task, q))
                .filter(task -> inBucket(task, bucket))
                .filter(task -> from == null || (task.getDueDate() != null && !task.getDueDate().isBefore(from)))
                .filter(task -> to == null || (task.getDueDate() != null && !task.getDueDate().isAfter(to)))
                .map(task -> view(task, false))
                .toList();
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        int start = Math.min(safePage * safeSize, rows.size());
        int end = Math.min(start + safeSize, rows.size());
        return new PageResult<>(rows.subList(start, end), safePage, safeSize, rows.size());
    }

    @Transactional(readOnly = true)
    public TaskView get(UserEntity user, UUID id) {
        return view(support.task(user, id), true);
    }

    @Transactional
    public TaskView create(UserEntity user, TaskRequest request) {
        PmTask task = new PmTask();
        task.setUser(user);
        apply(user, task, request, true);
        task = taskRepository.save(task);
        if (request.dependsOnId() != null) {
            link(user, task, request.dependsOnId());
        }
        if (request.frequency() != null && !request.frequency().isBlank()) {
            task.setSchedule(schedule(user, task, request));
        }
        support.activity(user, task.getProject(), task.getId(), "TASK_CREATED", "Task created: " + task.getTitle());
        return view(task, true);
    }

    @Transactional
    public TaskView update(UserEntity user, UUID id, TaskRequest request) {
        PmTask task = support.task(user, id);
        String scope = request.scope() == null ? "THIS_ONLY" : request.scope().trim().toUpperCase(Locale.ROOT);
        apply(user, task, request, false);
        if (request.dependsOnId() != null) {
            boolean linked = dependencyRepository.findByTask_Id(task.getId()).stream()
                    .anyMatch(item -> request.dependsOnId().equals(item.getDependsOn().getId()));
            if (!linked) {
                link(user, task, request.dependsOnId());
            }
        }
        if (request.frequency() != null && !request.frequency().isBlank() && task.getSchedule() == null) {
            task.setSchedule(schedule(user, task, request));
        }
        if (task.getSchedule() != null && !"THIS_ONLY".equals(scope)) {
            PmRecurrence schedule = task.getSchedule();
            if (request.frequency() != null && !request.frequency().isBlank()) {
                schedule.setFrequency(PmSupport.code(request.frequency(), PmSupport.FREQUENCIES, "frequency"));
                schedule.setDayOfWeek(request.dayOfWeek());
                schedule.setDayOfMonth(request.dayOfMonth());
                schedule.setIntervalDays(request.intervalDays());
            }
            schedule.setTitle(task.getTitle());
            schedule.setDescription(task.getDescription());
            schedule.setPriority(task.getPriority());
            schedule.setNotes(task.getNotes());
            schedule.setTags(task.getTags());
            schedule.setCategory(task.getCategory());
            schedule.setEstimatedMinutes(task.getEstimatedMinutes());
            if ("ALL_FUTURE".equals(scope)) {
                for (PmTask future : taskRepository.findBySchedule_IdAndDueDateGreaterThanEqualAndStatusNot(
                        schedule.getId(), LocalDate.now(), "COMPLETED")) {
                    if (!future.getId().equals(task.getId())) {
                        future.setTitle(task.getTitle());
                        future.setDescription(task.getDescription());
                        future.setPriority(task.getPriority());
                        future.setNotes(task.getNotes());
                        future.setTags(task.getTags());
                    }
                }
            }
        }
        support.activity(user, task.getProject(), task.getId(), "TASK_UPDATED", "Task updated: " + task.getTitle());
        return view(task, true);
    }

    @Transactional
    public void delete(UserEntity user, UUID id) {
        PmTask task = support.task(user, id);
        dependencyRepository.deleteByTask_IdOrDependsOn_Id(task.getId(), task.getId());
        support.activity(user, task.getProject(), null, "TASK_UPDATED", "Task removed: " + task.getTitle());
        taskRepository.delete(task);
    }

    @Transactional
    public TaskView status(UserEntity user, UUID id, StatusChange change) {
        PmTask task = support.task(user, id);
        String next = PmSupport.code(change.status(), PmSupport.TASK_STATUSES, "status");
        if ("COMPLETED".equals(next)) {
            List<String> blocking = dependencyRepository.findByTask_Id(task.getId()).stream()
                    .map(PmDependency::getDependsOn)
                    .filter(item -> !"COMPLETED".equals(item.getStatus()))
                    .map(PmTask::getTitle)
                    .toList();
            if (!blocking.isEmpty() && !Boolean.TRUE.equals(change.acknowledgeDependencies())) {
                throw ApiException.badRequest("Finish or acknowledge dependencies first: " + String.join(", ", blocking));
            }
            if (task.getCompletedAt() == null) {
                task.setCompletedAt(Instant.now());
            }
            task.setProgressPercent(new BigDecimal("100.00"));
            support.activity(user, task.getProject(), task.getId(), "TASK_COMPLETED", "Task completed: " + task.getTitle());
            spawnNext(task);
        } else if ("COMPLETED".equals(task.getStatus())) {
            support.activity(user, task.getProject(), task.getId(), "TASK_REOPENED",
                    "Task reopened: " + task.getTitle() + (task.getCompletedAt() == null ? "" : ". Previously completed " + task.getCompletedAt()));
            task.setCompletedAt(null);
        } else {
            support.activity(user, task.getProject(), task.getId(), "STATUS_CHANGED", "Status changed to " + next + " for " + task.getTitle());
        }
        if ("BLOCKED".equals(next)) {
            notificationService.notifyOnce(user, "TASK_BLOCKED", "TASK", task.getId(), LocalDate.now(), "Task blocked", task.getTitle() + " is blocked.");
        }
        task.setStatus(next);
        return view(task, true);
    }

    @Transactional
    public TaskView priority(UserEntity user, UUID id, PriorityChange change) {
        PmTask task = support.task(user, id);
        String next = PmSupport.code(change.priority(), PmSupport.TASK_PRIORITIES, "priority");
        task.setPriority(next);
        support.activity(user, task.getProject(), task.getId(), "PRIORITY_CHANGED", "Priority changed to " + next + " for " + task.getTitle());
        return view(task, true);
    }

    @Transactional
    public TaskView progress(UserEntity user, UUID id, ProgressChange change) {
        PmTask task = support.task(user, id);
        if (!subtaskRepository.findByTask_IdOrderBySortOrderAsc(task.getId()).isEmpty()) {
            throw ApiException.badRequest("Progress follows the subtasks on this task");
        }
        BigDecimal value = change.progressPercent() == null ? BigDecimal.ZERO : change.progressPercent();
        if (value.compareTo(BigDecimal.ZERO) < 0 || value.compareTo(new BigDecimal("100")) > 0) {
            throw ApiException.badRequest("Progress must be between 0 and 100");
        }
        task.setManualProgress(true);
        task.setProgressPercent(value.setScale(2, RoundingMode.HALF_UP));
        return view(task, true);
    }

    @Transactional(readOnly = true)
    public List<SubtaskView> subtasks(UserEntity user, UUID taskId) {
        support.task(user, taskId);
        return subtaskRepository.findByTask_IdOrderBySortOrderAsc(taskId).stream().map(this::subtaskView).toList();
    }

    @Transactional
    public SubtaskView addSubtask(UserEntity user, UUID taskId, SubtaskRequest request) {
        PmTask task = support.task(user, taskId);
        PmSubtask subtask = new PmSubtask();
        subtask.setTask(task);
        subtask.setTitle(request.title().trim());
        subtask.setCompleted(Boolean.TRUE.equals(request.completed()));
        subtask.setSortOrder(subtaskRepository.findByTask_IdOrderBySortOrderAsc(taskId).size());
        subtask = subtaskRepository.save(subtask);
        refreshProgress(task);
        return subtaskView(subtask);
    }

    @Transactional
    public SubtaskView updateSubtask(UserEntity user, UUID id, SubtaskRequest request) {
        PmSubtask subtask = subtaskRepository.findByIdAndTask_User_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Subtask not found"));
        subtask.setTitle(request.title().trim());
        if (request.completed() != null) {
            subtask.setCompleted(request.completed());
        }
        refreshProgress(subtask.getTask());
        return subtaskView(subtask);
    }

    @Transactional
    public void deleteSubtask(UserEntity user, UUID id) {
        PmSubtask subtask = subtaskRepository.findByIdAndTask_User_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Subtask not found"));
        PmTask task = subtask.getTask();
        subtaskRepository.delete(subtask);
        refreshProgress(task);
    }

    @Transactional(readOnly = true)
    public List<ChecklistView> checklist(UserEntity user, UUID taskId) {
        support.task(user, taskId);
        return checklistRepository.findByTask_IdOrderBySortOrderAsc(taskId).stream().map(this::checkView).toList();
    }

    @Transactional
    public ChecklistView addCheck(UserEntity user, UUID taskId, ChecklistRequest request) {
        PmTask task = support.task(user, taskId);
        PmChecklist item = new PmChecklist();
        item.setTask(task);
        item.setLabel(request.label().trim());
        item.setDone(Boolean.TRUE.equals(request.done()));
        item.setSortOrder(checklistRepository.findByTask_IdOrderBySortOrderAsc(taskId).size());
        return checkView(checklistRepository.save(item));
    }

    @Transactional
    public ChecklistView updateCheck(UserEntity user, UUID id, ChecklistRequest request) {
        PmChecklist item = checklistRepository.findByIdAndTask_User_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Checklist item not found"));
        item.setLabel(request.label().trim());
        if (request.done() != null) {
            item.setDone(request.done());
        }
        return checkView(item);
    }

    @Transactional
    public void deleteCheck(UserEntity user, UUID id) {
        PmChecklist item = checklistRepository.findByIdAndTask_User_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Checklist item not found"));
        checklistRepository.delete(item);
    }

    @Transactional
    public void generateDue(UserEntity user) {
        for (PmRecurrence schedule : recurrenceRepository.findByStatus("ACTIVE")) {
            if (!schedule.getUser().getId().equals(user.getId()) || schedule.getNextDate() == null) {
                continue;
            }
            if (!schedule.getNextDate().isAfter(LocalDate.now()) && !taskRepository.existsBySchedule_IdAndOccurrenceDate(schedule.getId(), schedule.getNextDate())) {
                materialize(schedule, schedule.getNextDate());
            }
        }
    }

    public List<PmTask> all(UserEntity user) {
        return taskRepository.findByUser_IdOrderByDueDateAsc(user.getId());
    }

    public TaskView view(PmTask task, boolean details) {
        List<PmSubtask> subs = subtaskRepository.findByTask_IdOrderBySortOrderAsc(task.getId());
        List<PmChecklist> checks = details ? checklistRepository.findByTask_IdOrderBySortOrderAsc(task.getId()) : List.of();
        long done = subs.stream().filter(PmSubtask::isCompleted).count();
        long checksDone = checks.stream().filter(PmChecklist::isDone).count();
        PmProject project = task.getProject();
        return new TaskView(
                task.getId(),
                project == null ? null : project.getId(),
                project == null ? null : project.getName(),
                project == null ? "#FF8A00" : project.getColor(),
                task.getTitle(),
                task.getDescription(),
                task.getCategory(),
                task.getStartDate(),
                task.getDueDate(),
                task.getPriority(),
                task.getStatus(),
                task.getEstimatedMinutes(),
                task.getActualMinutes(),
                task.getProgressPercent(),
                task.getNotes(),
                task.getTags(),
                task.isMyDay(),
                task.getCompletedAt() == null ? null : task.getCompletedAt().toString(),
                PmSupport.overdue(task.getDueDate(), task.getStatus()),
                subs.size(),
                (int) done,
                checks.size(),
                (int) checksDone,
                task.getNotes() != null && !task.getNotes().isBlank(),
                attachmentRepository.countByTask_Id(task.getId()) > 0,
                task.getSchedule() == null ? null : task.getSchedule().getId(),
                task.getSchedule() == null ? null : task.getSchedule().getFrequency(),
                details ? subs.stream().map(this::subtaskView).toList() : List.of(),
                details ? checks.stream().map(this::checkView).toList() : List.of(),
                details ? dependencyRepository.findByTask_Id(task.getId()).stream().map(item -> item.getDependsOn().getId()).toList() : List.of()
        );
    }

    private void apply(UserEntity user, PmTask task, TaskRequest request, boolean creating) {
        task.setTitle(request.title().trim());
        task.setDescription(PmSupport.blankToNull(request.description()));
        task.setCategory(PmSupport.blankToNull(request.category()));
        task.setStartDate(request.startDate());
        task.setDueDate(request.dueDate());
        task.setPriority(PmSupport.code(request.priority(), PmSupport.TASK_PRIORITIES, "priority"));
        String status = PmSupport.code(request.status(), PmSupport.TASK_STATUSES, "status");
        if (creating || task.getStatus() == null) {
            task.setStatus(status);
        } else if (!status.equals(task.getStatus())) {
            task.setStatus(status);
            if ("COMPLETED".equals(status) && task.getCompletedAt() == null) {
                task.setCompletedAt(Instant.now());
            }
        }
        task.setEstimatedMinutes(request.estimatedMinutes());
        task.setActualMinutes(request.actualMinutes() == null ? task.getActualMinutes() : Math.max(0, request.actualMinutes()));
        task.setNotes(PmSupport.blankToNull(request.notes()));
        task.setTags(PmSupport.clip(request.tags(), 500));
        if (request.myDay() != null) {
            task.setMyDay(request.myDay());
        }
        if (request.projectId() != null) {
            task.setProject(support.project(user, request.projectId()));
        } else if (creating) {
            task.setProject(null);
        }
        if (subtaskRepository.findByTask_IdOrderBySortOrderAsc(task.getId() == null ? UUID.randomUUID() : task.getId()).isEmpty() && request.progressPercent() != null) {
            task.setProgressPercent(request.progressPercent().setScale(2, RoundingMode.HALF_UP));
            task.setManualProgress(true);
        }
        if (task.getProgressPercent() == null) {
            task.setProgressPercent(BigDecimal.ZERO);
        }
    }

    private void link(UserEntity user, PmTask task, UUID dependsOnId) {
        PmTask other = support.task(user, dependsOnId);
        if (other.getId().equals(task.getId())) {
            throw ApiException.badRequest("A task cannot depend on itself");
        }
        PmDependency dependency = new PmDependency();
        dependency.setTask(task);
        dependency.setDependsOn(other);
        dependencyRepository.save(dependency);
    }

    private PmRecurrence schedule(UserEntity user, PmTask task, TaskRequest request) {
        PmRecurrence schedule = new PmRecurrence();
        schedule.setUser(user);
        schedule.setProject(task.getProject());
        schedule.setTitle(task.getTitle());
        schedule.setDescription(task.getDescription());
        schedule.setCategory(task.getCategory());
        schedule.setPriority(task.getPriority());
        schedule.setFrequency(PmSupport.code(request.frequency(), PmSupport.FREQUENCIES, "frequency"));
        schedule.setDayOfWeek(request.dayOfWeek());
        schedule.setDayOfMonth(request.dayOfMonth());
        schedule.setIntervalDays(request.intervalDays());
        schedule.setStatus("ACTIVE");
        schedule.setEstimatedMinutes(task.getEstimatedMinutes());
        schedule.setNotes(task.getNotes());
        schedule.setTags(task.getTags());
        LocalDate anchor = task.getDueDate() == null ? LocalDate.now() : task.getDueDate();
        schedule.setNextDate(advance(anchor, schedule));
        schedule = recurrenceRepository.save(schedule);
        task.setSchedule(schedule);
        task.setOccurrenceDate(anchor);
        return schedule;
    }

    private void spawnNext(PmTask task) {
        PmRecurrence schedule = task.getSchedule();
        if (schedule == null || !"ACTIVE".equals(schedule.getStatus())) {
            return;
        }
        LocalDate anchor = task.getDueDate() == null ? LocalDate.now() : task.getDueDate();
        LocalDate next = advance(anchor, schedule);
        if (!taskRepository.existsBySchedule_IdAndOccurrenceDate(schedule.getId(), next)) {
            materialize(schedule, next);
            notificationService.notifyOnce(schedule.getUser(), "TASK_RECURRING", "TASK", schedule.getId(), next,
                    "Recurring task ready", schedule.getTitle() + " is scheduled for " + next);
        }
    }

    private void materialize(PmRecurrence schedule, LocalDate date) {
        PmTask task = new PmTask();
        task.setUser(schedule.getUser());
        task.setProject(schedule.getProject());
        task.setSchedule(schedule);
        task.setTitle(schedule.getTitle());
        task.setDescription(schedule.getDescription());
        task.setCategory(schedule.getCategory());
        task.setDueDate(date);
        task.setOccurrenceDate(date);
        task.setPriority(schedule.getPriority());
        task.setStatus("TODO");
        task.setEstimatedMinutes(schedule.getEstimatedMinutes());
        task.setActualMinutes(0);
        task.setProgressPercent(BigDecimal.ZERO);
        task.setManualProgress(true);
        task.setNotes(schedule.getNotes());
        task.setTags(schedule.getTags());
        taskRepository.save(task);
        schedule.setNextDate(advance(date, schedule));
    }

    private LocalDate advance(LocalDate from, PmRecurrence schedule) {
        return switch (schedule.getFrequency()) {
            case "DAILY" -> from.plusDays(1);
            case "WEEKLY" -> from.plusWeeks(1);
            case "BIWEEKLY" -> from.plusWeeks(2);
            case "MONTHLY" -> from.plusMonths(1);
            case "YEARLY" -> from.plusYears(1);
            default -> from.plusDays(schedule.getIntervalDays() == null || schedule.getIntervalDays() < 1 ? 1 : schedule.getIntervalDays());
        };
    }

    private void refreshProgress(PmTask task) {
        List<PmSubtask> subs = subtaskRepository.findByTask_IdOrderBySortOrderAsc(task.getId());
        if (subs.isEmpty()) {
            task.setManualProgress(true);
            return;
        }
        long done = subs.stream().filter(PmSubtask::isCompleted).count();
        task.setManualProgress(false);
        task.setProgressPercent(BigDecimal.valueOf(done * 100.0 / subs.size()).setScale(2, RoundingMode.HALF_UP));
    }

    private boolean matches(PmTask task, String q) {
        if (q == null || q.isBlank()) {
            return true;
        }
        String needle = q.toLowerCase(Locale.ROOT);
        return contains(task.getTitle(), needle) || contains(task.getDescription(), needle) || contains(task.getTags(), needle)
                || contains(task.getCategory(), needle) || (task.getProject() != null && contains(task.getProject().getName(), needle));
    }

    private boolean inBucket(PmTask task, String bucket) {
        if (bucket == null || bucket.isBlank() || "all".equalsIgnoreCase(bucket)) {
            return true;
        }
        LocalDate today = LocalDate.now();
        return switch (bucket.toLowerCase(Locale.ROOT)) {
            case "today", "myday" -> !PmSupport.closed(task.getStatus()) && (task.isMyDay() || today.equals(task.getDueDate()));
            case "upcoming" -> task.getDueDate() != null && !task.getDueDate().isBefore(today) && !task.getDueDate().isAfter(today.plusDays(7)) && !PmSupport.closed(task.getStatus());
            case "overdue" -> PmSupport.overdue(task.getDueDate(), task.getStatus());
            case "completed" -> "COMPLETED".equals(task.getStatus());
            case "unscheduled" -> task.getDueDate() == null && !PmSupport.closed(task.getStatus());
            default -> true;
        };
    }

    private boolean contains(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private SubtaskView subtaskView(PmSubtask subtask) {
        return new SubtaskView(subtask.getId(), subtask.getTitle(), subtask.isCompleted(), subtask.getSortOrder());
    }

    private ChecklistView checkView(PmChecklist item) {
        return new ChecklistView(item.getId(), item.getLabel(), item.isDone(), item.getSortOrder());
    }

    @Transactional(readOnly = true)
    public ReportTable report(UserEntity user, UUID projectId) {
        List<String> columns = List.of("Title", "Project", "Status", "Priority", "Start", "Due", "Progress", "Category");
        List<List<String>> rows = new ArrayList<>();
        List<String> rowIds = new ArrayList<>();
        List<String> rowKinds = new ArrayList<>();
        for (PmTask task : taskRepository.findByUser_IdOrderByDueDateAsc(user.getId())) {
            if (projectId != null && (task.getProject() == null || !projectId.equals(task.getProject().getId()))) {
                continue;
            }
            rows.add(List.of(
                    task.getTitle(),
                    task.getProject() == null ? "" : task.getProject().getName(),
                    task.getStatus(),
                    task.getPriority(),
                    String.valueOf(task.getStartDate()),
                    String.valueOf(task.getDueDate()),
                    task.getProgressPercent() == null ? "0" : task.getProgressPercent().toPlainString(),
                    task.getCategory() == null ? "" : task.getCategory()
            ));
            rowIds.add(task.getId().toString());
            rowKinds.add("TASK");
        }
        return new ReportTable("Task report", "NAD", columns, rows, List.of(), rowIds, rowKinds);
    }

    @Transactional
    public void scheduleStatus(UserEntity user, UUID id, String status) {
        PmRecurrence schedule = recurrenceRepository.findByIdAndUser_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Recurring task not found"));
        String next = status == null ? "" : status.trim().toUpperCase(Locale.ROOT);
        if (!next.equals("ACTIVE") && !next.equals("PAUSED") && !next.equals("STOPPED")) {
            throw ApiException.badRequest("Use ACTIVE, PAUSED or STOPPED");
        }
        schedule.setStatus(next);
    }

    public List<TaskView> attention(UserEntity user) {
        return all(user).stream()
                .filter(task -> PmSupport.overdue(task.getDueDate(), task.getStatus()) || "BLOCKED".equals(task.getStatus()) || "URGENT".equals(task.getPriority()) || "CRITICAL".equals(task.getPriority()))
                .filter(task -> !PmSupport.closed(task.getStatus()))
                .sorted(Comparator.comparing(task -> task.getDueDate() == null ? LocalDate.MAX : task.getDueDate()))
                .limit(8)
                .map(task -> view(task, false))
                .collect(ArrayList::new, ArrayList::add, ArrayList::addAll);
    }
}
