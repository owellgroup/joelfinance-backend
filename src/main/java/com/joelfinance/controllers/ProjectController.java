package com.joelfinance.controllers;

import com.joelfinance.dto.ApiResponse;
import com.joelfinance.dto.Contracts.ReportTable;
import com.joelfinance.dto.ProjectContracts.AnalyticsView;
import com.joelfinance.dto.ProjectContracts.AttachmentView;
import com.joelfinance.dto.ProjectContracts.CalendarEvent;
import com.joelfinance.dto.ProjectContracts.ChecklistRequest;
import com.joelfinance.dto.ProjectContracts.DashboardView;
import com.joelfinance.dto.ProjectContracts.ExpenseRequest;
import com.joelfinance.dto.ProjectContracts.MilestoneRequest;
import com.joelfinance.dto.ProjectContracts.NoteRequest;
import com.joelfinance.dto.ProjectContracts.PageResult;
import com.joelfinance.dto.ProjectContracts.PriorityChange;
import com.joelfinance.dto.ProjectContracts.ProgressChange;
import com.joelfinance.dto.ProjectContracts.ProjectRequest;
import com.joelfinance.dto.ProjectContracts.ProjectView;
import com.joelfinance.dto.ProjectContracts.SearchResult;
import com.joelfinance.dto.ProjectContracts.StatusChange;
import com.joelfinance.dto.ProjectContracts.SubtaskRequest;
import com.joelfinance.dto.ProjectContracts.TaskRequest;
import com.joelfinance.dto.ProjectContracts.TaskView;
import com.joelfinance.dto.ProjectContracts.CategoryView;
import com.joelfinance.security.CurrentUser;
import com.joelfinance.services.ExportService;
import com.joelfinance.services.ProjectFileService;
import com.joelfinance.services.ProjectManagementService;
import com.joelfinance.services.ProjectReminderService;
import com.joelfinance.services.TaskManagementService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class ProjectController {
    private final ProjectManagementService projects;
    private final TaskManagementService tasks;
    private final ProjectFileService files;
    private final ProjectReminderService reminders;
    private final ExportService exportService;
    private final CurrentUser currentUser;

    public ProjectController(ProjectManagementService projects, TaskManagementService tasks, ProjectFileService files, ProjectReminderService reminders, ExportService exportService, CurrentUser currentUser) {
        this.projects = projects;
        this.tasks = tasks;
        this.files = files;
        this.reminders = reminders;
        this.exportService = exportService;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/projects/dashboard")
    public ApiResponse<DashboardView> dashboard() {
        return ApiResponse.ok(projects.dashboard(currentUser.require()));
    }

    @GetMapping("/api/projects/analytics")
    public ApiResponse<AnalyticsView> analytics(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        return ApiResponse.ok(projects.analytics(currentUser.require(), projectId, from, to));
    }

    @GetMapping("/api/projects/calendar")
    public ApiResponse<List<CalendarEvent>> calendar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to
    ) {
        LocalDate start = from == null ? LocalDate.now().withDayOfMonth(1) : from;
        LocalDate end = to == null ? start.plusMonths(1).minusDays(1) : to;
        return ApiResponse.ok(projects.calendar(currentUser.require(), start, end));
    }

    @GetMapping("/api/projects/search")
    public ApiResponse<SearchResult> search(@RequestParam(required = false) String q) {
        return ApiResponse.ok(projects.search(currentUser.require(), q));
    }

    @GetMapping("/api/projects/categories")
    public ApiResponse<List<CategoryView>> categories() {
        return ApiResponse.ok(projects.categories(currentUser.require()));
    }

    @PostMapping("/api/projects/categories")
    public ApiResponse<CategoryView> addCategory(@RequestBody Map<String, String> body) {
        return ApiResponse.ok(projects.addCategoryView(currentUser.require(), body.get("name")));
    }

    @DeleteMapping("/api/projects/categories/{id}")
    public ApiResponse<Void> deleteCategory(@PathVariable UUID id) {
        projects.deleteCategory(currentUser.require(), id);
        return ApiResponse.ok("Category deleted", null);
    }

    @GetMapping("/api/projects/reports/export")
    public ResponseEntity<byte[]> export(@RequestParam(defaultValue = "csv") String format, @RequestParam(required = false) UUID projectId) {
        ReportTable table = projects.report(currentUser.require(), projectId);
        var file = exportService.export(table, format);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.filename() + "\"").contentType(file.mediaType()).body(file.bytes());
    }

    @GetMapping("/api/projects")
    public ApiResponse<List<ProjectView>> list(@RequestParam(required = false) String q, @RequestParam(required = false) String status) {
        return ApiResponse.ok(projects.list(currentUser.require(), q, status));
    }

    @PostMapping("/api/projects")
    public ApiResponse<ProjectView> create(@Valid @RequestBody ProjectRequest request) {
        return ApiResponse.ok("Project created", projects.create(currentUser.require(), request));
    }

    @GetMapping("/api/projects/{id}")
    public ApiResponse<ProjectView> get(@PathVariable UUID id) {
        return ApiResponse.ok(projects.get(currentUser.require(), id));
    }

    @PutMapping("/api/projects/{id}")
    public ApiResponse<ProjectView> update(@PathVariable UUID id, @Valid @RequestBody ProjectRequest request) {
        return ApiResponse.ok("Project updated", projects.update(currentUser.require(), id, request));
    }

    @DeleteMapping("/api/projects/{id}")
    public ApiResponse<Void> delete(@PathVariable UUID id) {
        projects.delete(currentUser.require(), id);
        return ApiResponse.ok("Project deleted", null);
    }

    @PatchMapping("/api/projects/{id}/status")
    public ApiResponse<ProjectView> status(@PathVariable UUID id, @RequestBody StatusChange change) {
        return ApiResponse.ok(projects.status(currentUser.require(), id, change.status()));
    }

    @PatchMapping("/api/projects/{id}/archive")
    public ApiResponse<ProjectView> archive(@PathVariable UUID id, @RequestBody Map<String, Boolean> body) {
        return ApiResponse.ok(projects.archive(currentUser.require(), id, body.get("archived") == null || body.get("archived")));
    }

    @GetMapping("/api/projects/{id}/milestones")
    public ApiResponse<List<com.joelfinance.dto.ProjectContracts.MilestoneView>> milestones(@PathVariable UUID id) {
        return ApiResponse.ok(projects.milestones(currentUser.require(), id));
    }

    @PostMapping("/api/projects/{id}/milestones")
    public ApiResponse<com.joelfinance.dto.ProjectContracts.MilestoneView> addMilestone(@PathVariable UUID id, @Valid @RequestBody MilestoneRequest request) {
        return ApiResponse.ok(projects.addMilestone(currentUser.require(), id, request));
    }

    @PutMapping("/api/milestones/{id}")
    public ApiResponse<com.joelfinance.dto.ProjectContracts.MilestoneView> updateMilestone(@PathVariable UUID id, @Valid @RequestBody MilestoneRequest request) {
        return ApiResponse.ok(projects.updateMilestone(currentUser.require(), id, request));
    }

    @DeleteMapping("/api/milestones/{id}")
    public ApiResponse<Void> deleteMilestone(@PathVariable UUID id) {
        projects.deleteMilestone(currentUser.require(), id);
        return ApiResponse.ok("Milestone removed", null);
    }

    @GetMapping("/api/projects/{id}/expenses")
    public ApiResponse<List<com.joelfinance.dto.ProjectContracts.ExpenseView>> expenses(@PathVariable UUID id) {
        return ApiResponse.ok(projects.expenses(currentUser.require(), id));
    }

    @PostMapping("/api/projects/{id}/expenses")
    public ApiResponse<com.joelfinance.dto.ProjectContracts.ExpenseView> addExpense(@PathVariable UUID id, @Valid @RequestBody ExpenseRequest request) {
        return ApiResponse.ok(projects.addExpense(currentUser.require(), id, request));
    }

    @PutMapping("/api/project-expenses/{id}")
    public ApiResponse<com.joelfinance.dto.ProjectContracts.ExpenseView> updateExpense(@PathVariable UUID id, @Valid @RequestBody ExpenseRequest request) {
        return ApiResponse.ok(projects.updateExpense(currentUser.require(), id, request));
    }

    @DeleteMapping("/api/project-expenses/{id}")
    public ApiResponse<Void> deleteExpense(@PathVariable UUID id) {
        projects.deleteExpense(currentUser.require(), id);
        return ApiResponse.ok("Expense removed", null);
    }

    @GetMapping("/api/projects/{id}/notes")
    public ApiResponse<List<com.joelfinance.dto.ProjectContracts.NoteView>> notes(@PathVariable UUID id) {
        return ApiResponse.ok(projects.notes(currentUser.require(), id));
    }

    @PostMapping("/api/projects/{id}/notes")
    public ApiResponse<com.joelfinance.dto.ProjectContracts.NoteView> addNote(@PathVariable UUID id, @Valid @RequestBody NoteRequest request) {
        return ApiResponse.ok(projects.addNote(currentUser.require(), id, request));
    }

    @PutMapping("/api/project-notes/{id}")
    public ApiResponse<com.joelfinance.dto.ProjectContracts.NoteView> updateNote(@PathVariable UUID id, @Valid @RequestBody NoteRequest request) {
        return ApiResponse.ok(projects.updateNote(currentUser.require(), id, request));
    }

    @DeleteMapping("/api/project-notes/{id}")
    public ApiResponse<Void> deleteNote(@PathVariable UUID id) {
        projects.deleteNote(currentUser.require(), id);
        return ApiResponse.ok("Note removed", null);
    }

    @GetMapping("/api/projects/{id}/activities")
    public ApiResponse<List<com.joelfinance.dto.ProjectContracts.ActivityView>> activities(@PathVariable UUID id) {
        return ApiResponse.ok(projects.activities(currentUser.require(), id));
    }

    @GetMapping("/api/projects/{id}/attachments")
    public ApiResponse<List<AttachmentView>> attachments(@PathVariable UUID id) {
        return ApiResponse.ok(files.list(currentUser.require(), id));
    }

    @PostMapping(value = "/api/projects/{id}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<AttachmentView> upload(@PathVariable UUID id, @RequestParam("file") MultipartFile file, @RequestParam(required = false) UUID taskId) {
        return ApiResponse.ok("File uploaded", files.store(currentUser.require(), id, taskId, file));
    }

    @GetMapping("/api/project-attachments/{id}")
    public ResponseEntity<Resource> download(@PathVariable UUID id) {
        ProjectFileService.Stored stored = files.download(currentUser.require(), id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + stored.filename().replace("\"", "") + "\"")
                .contentType(MediaType.parseMediaType(stored.contentType()))
                .body(stored.resource());
    }

    @DeleteMapping("/api/project-attachments/{id}")
    public ApiResponse<Void> deleteFile(@PathVariable UUID id) {
        files.delete(currentUser.require(), id);
        return ApiResponse.ok("File removed", null);
    }

    @GetMapping("/api/tasks/reports/export")
    public ResponseEntity<byte[]> exportTasks(@RequestParam(defaultValue = "csv") String format, @RequestParam(required = false) UUID projectId) {
        ReportTable table = tasks.report(currentUser.require(), projectId);
        var file = exportService.export(table, format);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.filename() + "\"").contentType(file.mediaType()).body(file.bytes());
    }

    @GetMapping("/api/tasks")
    public ApiResponse<PageResult<TaskView>> tasks(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String bucket,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size
    ) {
        return ApiResponse.ok(tasks.list(currentUser.require(), projectId, status, priority, q, bucket, from, to, page, size));
    }

    @PostMapping("/api/tasks")
    public ApiResponse<TaskView> createTask(@Valid @RequestBody TaskRequest request) {
        return ApiResponse.ok("Task created", tasks.create(currentUser.require(), request));
    }

    @GetMapping("/api/tasks/{id}")
    public ApiResponse<TaskView> task(@PathVariable UUID id) {
        return ApiResponse.ok(tasks.get(currentUser.require(), id));
    }

    @PutMapping("/api/tasks/{id}")
    public ApiResponse<TaskView> updateTask(@PathVariable UUID id, @Valid @RequestBody TaskRequest request) {
        return ApiResponse.ok("Task updated", tasks.update(currentUser.require(), id, request));
    }

    @DeleteMapping("/api/tasks/{id}")
    public ApiResponse<Void> deleteTask(@PathVariable UUID id) {
        tasks.delete(currentUser.require(), id);
        return ApiResponse.ok("Task removed", null);
    }

    @PatchMapping("/api/tasks/{id}/status")
    public ApiResponse<TaskView> taskStatus(@PathVariable UUID id, @RequestBody StatusChange change) {
        return ApiResponse.ok(tasks.status(currentUser.require(), id, change));
    }

    @PatchMapping("/api/tasks/{id}/priority")
    public ApiResponse<TaskView> taskPriority(@PathVariable UUID id, @RequestBody PriorityChange change) {
        return ApiResponse.ok(tasks.priority(currentUser.require(), id, change));
    }

    @PatchMapping("/api/tasks/{id}/progress")
    public ApiResponse<TaskView> taskProgress(@PathVariable UUID id, @Valid @RequestBody ProgressChange change) {
        return ApiResponse.ok(tasks.progress(currentUser.require(), id, change));
    }

    @PatchMapping("/api/tasks/schedules/{id}")
    public ApiResponse<Void> schedule(@PathVariable UUID id, @RequestBody StatusChange change) {
        tasks.scheduleStatus(currentUser.require(), id, change.status());
        return ApiResponse.ok("Recurrence updated", null);
    }

    @GetMapping("/api/tasks/{id}/subtasks")
    public ApiResponse<List<com.joelfinance.dto.ProjectContracts.SubtaskView>> subtasks(@PathVariable UUID id) {
        return ApiResponse.ok(tasks.subtasks(currentUser.require(), id));
    }

    @PostMapping("/api/tasks/{id}/subtasks")
    public ApiResponse<com.joelfinance.dto.ProjectContracts.SubtaskView> addSubtask(@PathVariable UUID id, @Valid @RequestBody SubtaskRequest request) {
        return ApiResponse.ok(tasks.addSubtask(currentUser.require(), id, request));
    }

    @PutMapping("/api/subtasks/{id}")
    public ApiResponse<com.joelfinance.dto.ProjectContracts.SubtaskView> updateSubtask(@PathVariable UUID id, @Valid @RequestBody SubtaskRequest request) {
        return ApiResponse.ok(tasks.updateSubtask(currentUser.require(), id, request));
    }

    @DeleteMapping("/api/subtasks/{id}")
    public ApiResponse<Void> deleteSubtask(@PathVariable UUID id) {
        tasks.deleteSubtask(currentUser.require(), id);
        return ApiResponse.ok("Subtask removed", null);
    }

    @GetMapping("/api/tasks/{id}/checklists")
    public ApiResponse<List<com.joelfinance.dto.ProjectContracts.ChecklistView>> checklist(@PathVariable UUID id) {
        return ApiResponse.ok(tasks.checklist(currentUser.require(), id));
    }

    @PostMapping("/api/tasks/{id}/checklists")
    public ApiResponse<com.joelfinance.dto.ProjectContracts.ChecklistView> addCheck(@PathVariable UUID id, @Valid @RequestBody ChecklistRequest request) {
        return ApiResponse.ok(tasks.addCheck(currentUser.require(), id, request));
    }

    @PatchMapping("/api/checklists/{id}")
    public ApiResponse<com.joelfinance.dto.ProjectContracts.ChecklistView> updateCheck(@PathVariable UUID id, @RequestBody ChecklistRequest request) {
        return ApiResponse.ok(tasks.updateCheck(currentUser.require(), id, request));
    }

    @DeleteMapping("/api/checklists/{id}")
    public ApiResponse<Void> deleteCheck(@PathVariable UUID id) {
        tasks.deleteCheck(currentUser.require(), id);
        return ApiResponse.ok("Checklist item removed", null);
    }

    @GetMapping("/api/project-notifications")
    public ApiResponse<Map<String, Object>> notices() {
        return ApiResponse.ok(reminders.list(currentUser.require()));
    }

    @PatchMapping("/api/project-notifications/{id}/read")
    public ApiResponse<Void> readNotice(@PathVariable UUID id) {
        reminders.read(currentUser.require(), id);
        return ApiResponse.ok(null);
    }

    @PatchMapping("/api/project-notifications/read-all")
    public ApiResponse<Void> readNotices() {
        reminders.readAll(currentUser.require());
        return ApiResponse.ok(null);
    }
}
