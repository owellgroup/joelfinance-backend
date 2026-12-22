package com.joelfinance.services;

import com.joelfinance.dto.Contracts.CategoryRequest;
import com.joelfinance.dto.Contracts.ExpenseCreateRequest;
import com.joelfinance.dto.Contracts.ReportTable;
import com.joelfinance.dto.ProjectContracts.CategoryView;
import com.joelfinance.dto.ProjectContracts.ActivityView;
import com.joelfinance.dto.ProjectContracts.AnalyticsView;
import com.joelfinance.dto.ProjectContracts.CalendarEvent;
import com.joelfinance.dto.ProjectContracts.DashboardView;
import com.joelfinance.dto.ProjectContracts.ExpenseRequest;
import com.joelfinance.dto.ProjectContracts.ExpenseView;
import com.joelfinance.dto.ProjectContracts.MilestoneRequest;
import com.joelfinance.dto.ProjectContracts.MilestoneView;
import com.joelfinance.dto.ProjectContracts.MonthCount;
import com.joelfinance.dto.ProjectContracts.NamedCount;
import com.joelfinance.dto.ProjectContracts.NoteRequest;
import com.joelfinance.dto.ProjectContracts.NoteView;
import com.joelfinance.dto.ProjectContracts.ProjectRequest;
import com.joelfinance.dto.ProjectContracts.ProjectView;
import com.joelfinance.dto.ProjectContracts.SearchResult;
import com.joelfinance.dto.ProjectContracts.TaskView;
import com.joelfinance.entities.ExpenseCategory;
import com.joelfinance.entities.ExpenseTransaction;
import com.joelfinance.entities.PmActivity;
import com.joelfinance.entities.PmCategory;
import com.joelfinance.entities.PmExpense;
import com.joelfinance.entities.PmMilestone;
import com.joelfinance.entities.PmNote;
import com.joelfinance.entities.PmProject;
import com.joelfinance.entities.PmTag;
import com.joelfinance.entities.PmTagLink;
import com.joelfinance.entities.PmTask;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.enums.ExpenseStatus;
import com.joelfinance.enums.PaymentMethod;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.ExpenseCategoryRepository;
import com.joelfinance.repositories.ExpenseTransactionRepository;
import com.joelfinance.repositories.PmActivityRepository;
import com.joelfinance.repositories.PmCategoryRepository;
import com.joelfinance.repositories.PmExpenseRepository;
import com.joelfinance.repositories.PmMilestoneRepository;
import com.joelfinance.repositories.PmNoteRepository;
import com.joelfinance.repositories.PmProjectRepository;
import com.joelfinance.repositories.PmTagLinkRepository;
import com.joelfinance.repositories.PmTagRepository;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class ProjectManagementService {
    private final PmSupport support;
    private final TaskManagementService tasks;
    private final PmProjectRepository projectRepository;
    private final PmCategoryRepository categoryRepository;
    private final PmTagRepository tagRepository;
    private final PmTagLinkRepository tagLinkRepository;
    private final PmMilestoneRepository milestoneRepository;
    private final PmExpenseRepository expenseRepository;
    private final PmNoteRepository noteRepository;
    private final PmActivityRepository activityRepository;
    private final ExpenseService expenseService;
    private final ExpenseCategoryRepository financeCategoryRepository;
    private final ExpenseTransactionRepository financeTransactionRepository;
    private final NotificationService notificationService;

    public ProjectManagementService(
            PmSupport support,
            TaskManagementService tasks,
            PmProjectRepository projectRepository,
            PmCategoryRepository categoryRepository,
            PmTagRepository tagRepository,
            PmTagLinkRepository tagLinkRepository,
            PmMilestoneRepository milestoneRepository,
            PmExpenseRepository expenseRepository,
            PmNoteRepository noteRepository,
            PmActivityRepository activityRepository,
            ExpenseService expenseService,
            ExpenseCategoryRepository financeCategoryRepository,
            ExpenseTransactionRepository financeTransactionRepository,
            NotificationService notificationService
    ) {
        this.support = support;
        this.tasks = tasks;
        this.projectRepository = projectRepository;
        this.categoryRepository = categoryRepository;
        this.tagRepository = tagRepository;
        this.tagLinkRepository = tagLinkRepository;
        this.milestoneRepository = milestoneRepository;
        this.expenseRepository = expenseRepository;
        this.noteRepository = noteRepository;
        this.activityRepository = activityRepository;
        this.expenseService = expenseService;
        this.financeCategoryRepository = financeCategoryRepository;
        this.financeTransactionRepository = financeTransactionRepository;
        this.notificationService = notificationService;
    }

    @Transactional
    public List<CategoryView> categories(UserEntity user) {
        support.ensureCategories(user);
        return categoryRepository.findByUser_IdOrderByNameAsc(user.getId()).stream()
                .map(category -> new CategoryView(category.getId(), category.getName(), category.isSystemCategory()))
                .toList();
    }

    @Transactional
    public CategoryView addCategoryView(UserEntity user, String name) {
        PmCategory category = addCategory(user, name);
        return new CategoryView(category.getId(), category.getName(), category.isSystemCategory());
    }

    @Transactional
    public void deleteCategory(UserEntity user, UUID id) {
        PmCategory category = categoryRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Category not found"));
        if (category.isSystemCategory()) {
            throw ApiException.badRequest("Built-in categories cannot be deleted");
        }
        if (projectRepository.countByCategory_Id(id) > 0) {
            throw ApiException.conflict("Move projects off this category before deleting it");
        }
        categoryRepository.delete(category);
    }

    @Transactional
    public PmCategory addCategory(UserEntity user, String name) {
        String clean = name == null ? "" : name.trim();
        if (clean.isBlank()) {
            throw ApiException.badRequest("Category name is required");
        }
        return categoryRepository.findByUser_IdAndNameIgnoreCase(user.getId(), clean).orElseGet(() -> {
            PmCategory category = new PmCategory();
            category.setUser(user);
            category.setName(clean);
            category.setSystemCategory(false);
            return categoryRepository.save(category);
        });
    }

    @Transactional(readOnly = true)
    public List<ProjectView> list(UserEntity user, String q, String status) {
        return projectRepository.findByUser_IdOrderByUpdatedAtDesc(user.getId()).stream()
                .filter(project -> status == null || status.isBlank() || project.getStatus().equalsIgnoreCase(status))
                .filter(project -> q == null || q.isBlank() || contains(project.getName(), q) || contains(project.getDescription(), q) || contains(project.getNotes(), q))
                .map(project -> view(project, tasks.all(user), expenseRepository.findByProject_User_Id(user.getId())))
                .toList();
    }

    @Transactional
    public ProjectView get(UserEntity user, UUID id) {
        return view(support.project(user, id), tasks.all(user), expenseRepository.findByProject_IdOrderByTransactionDateDesc(id));
    }

    @Transactional
    public ProjectView create(UserEntity user, ProjectRequest request) {
        support.ensureCategories(user);
        PmProject project = new PmProject();
        project.setUser(user);
        fill(user, project, request);
        project = projectRepository.save(project);
        replaceTags(user, project, request.tags());
        support.activity(user, project, null, "PROJECT_CREATED", "Project created: " + project.getName());
        return view(project, List.of(), List.of());
    }

    @Transactional
    public ProjectView update(UserEntity user, UUID id, ProjectRequest request) {
        PmProject project = support.project(user, id);
        LocalDate previousDeadline = project.getDeadline();
        fill(user, project, request);
        replaceTags(user, project, request.tags());
        support.activity(user, project, null, "PROJECT_UPDATED", "Project updated: " + project.getName());
        if (request.deadline() != null && !request.deadline().equals(previousDeadline)) {
            support.activity(user, project, null, "DEADLINE_CHANGED", "Deadline changed to " + request.deadline());
        }
        return get(user, project.getId());
    }

    @Transactional
    public ProjectView status(UserEntity user, UUID id, String status) {
        PmProject project = support.project(user, id);
        String next = PmSupport.code(status, PmSupport.PROJECT_STATUSES, "status");
        project.setStatus(next);
        project.setArchived("ARCHIVED".equals(next));
        if ("COMPLETED".equals(next)) {
            notificationService.notifyOnce(user, "PROJECT_COMPLETED", "PROJECT", project.getId(), LocalDate.now(), "Project completed", project.getName() + " is complete.");
        }
        support.activity(user, project, null, "STATUS_CHANGED", "Project status changed to " + next);
        return get(user, id);
    }

    @Transactional
    public ProjectView archive(UserEntity user, UUID id, boolean archived) {
        PmProject project = support.project(user, id);
        project.setArchived(archived);
        project.setStatus(archived ? "ARCHIVED" : "ON_HOLD");
        support.activity(user, project, null, archived ? "PROJECT_UPDATED" : "PROJECT_UPDATED", archived ? "Project archived" : "Project restored");
        return get(user, id);
    }

    @Transactional
    public void delete(UserEntity user, UUID id) {
        PmProject project = support.project(user, id);
        projectRepository.delete(project);
    }

    @Transactional(readOnly = true)
    public DashboardView dashboard(UserEntity user) {
        List<PmProject> projects = projectRepository.findByUser_IdOrderByUpdatedAtDesc(user.getId());
        List<PmTask> all = tasks.all(user);
        List<PmExpense> expenses = expenseRepository.findByProject_User_Id(user.getId());
        long active = projects.stream().filter(project -> !project.isArchived() && !PmSupport.closed(project.getStatus()) && !"ON_HOLD".equals(project.getStatus())).count();
        long completed = projects.stream().filter(project -> "COMPLETED".equals(project.getStatus())).count();
        long hold = projects.stream().filter(project -> "ON_HOLD".equals(project.getStatus())).count();
        long overdueProjects = projects.stream().filter(project -> PmSupport.overdue(project.getDeadline(), project.getStatus())).count();
        long doneTasks = all.stream().filter(task -> "COMPLETED".equals(task.getStatus())).count();
        long pending = all.stream().filter(task -> !PmSupport.closed(task.getStatus())).count();
        LocalDate today = LocalDate.now();
        List<TaskView> todayTasks = all.stream().filter(task -> !PmSupport.closed(task.getStatus()) && (task.isMyDay() || today.equals(task.getDueDate()))).limit(8).map(task -> tasks.view(task, false)).toList();
        List<TaskView> upcoming = all.stream().filter(task -> task.getDueDate() != null && !task.getDueDate().isBefore(today) && !task.getDueDate().isAfter(today.plusDays(7)) && !PmSupport.closed(task.getStatus())).limit(8).map(task -> tasks.view(task, false)).toList();
        List<TaskView> overdue = all.stream().filter(task -> PmSupport.overdue(task.getDueDate(), task.getStatus())).limit(8).map(task -> tasks.view(task, false)).toList();
        return new DashboardView(
                projects.size(), active, completed, hold, overdueProjects, all.size(), doneTasks, pending,
                projects.stream().limit(6).map(project -> view(project, all, expenses)).toList(),
                upcoming, overdue, todayTasks, tasks.attention(user),
                List.of(new NamedCount("Completed", completed, "#16A36A"), new NamedCount("Active", active, "#3986F7"), new NamedCount("On hold", hold, "#FF8A00")),
                counts(all.stream().map(PmTask::getStatus).toList(), null),
                counts(all.stream().map(PmTask::getPriority).toList(), null),
                activityRepository.findTop30ByUser_IdOrderByCreatedAtDesc(user.getId()).stream().map(this::activity).toList(),
                months(all)
        );
    }

    @Transactional(readOnly = true)
    public AnalyticsView analytics(UserEntity user, UUID projectId, LocalDate from, LocalDate to) {
        List<PmProject> projects = projectRepository.findByUser_IdOrderByUpdatedAtDesc(user.getId()).stream()
                .filter(project -> projectId == null || project.getId().equals(projectId)).toList();
        List<PmTask> all = tasks.all(user).stream()
                .filter(task -> projectId == null || (task.getProject() != null && projectId.equals(task.getProject().getId())))
                .filter(task -> from == null || task.getDueDate() == null || !task.getDueDate().isBefore(from))
                .filter(task -> to == null || task.getDueDate() == null || !task.getDueDate().isAfter(to))
                .toList();
        List<PmExpense> expenses = expenseRepository.findByProject_User_Id(user.getId());
        long done = all.stream().filter(task -> "COMPLETED".equals(task.getStatus())).count();
        long overdue = all.stream().filter(task -> PmSupport.overdue(task.getDueDate(), task.getStatus())).count();
        BigDecimal average = projects.isEmpty() ? BigDecimal.ZERO : projects.stream()
                .map(project -> progress(project, all))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(projects.size()), 2, RoundingMode.HALF_UP);
        BigDecimal rate = all.isEmpty() ? BigDecimal.ZERO : BigDecimal.valueOf(done * 100.0 / all.size()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal budget = projects.stream().map(PmProject::getEstimatedBudget).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal spent = expenses.stream().filter(item -> projectId == null || item.getProject().getId().equals(projectId)).map(PmExpense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal utilization = budget.signum() == 0 ? BigDecimal.ZERO : spent.multiply(new BigDecimal("100")).divide(budget, 2, RoundingMode.HALF_UP);
        Map<String, Long> categories = new LinkedHashMap<>();
        for (PmProject project : projects) {
            String name = project.getCategory() == null ? "Uncategorized" : project.getCategory().getName();
            categories.merge(name, 1L, Long::sum);
        }
        return new AnalyticsView(
                projects.size(),
                projects.stream().filter(project -> "COMPLETED".equals(project.getStatus())).count(),
                projects.stream().filter(project -> !project.isArchived() && !PmSupport.closed(project.getStatus()) && !"ON_HOLD".equals(project.getStatus())).count(),
                projects.stream().filter(project -> "ON_HOLD".equals(project.getStatus())).count(),
                projects.stream().filter(project -> PmSupport.overdue(project.getDeadline(), project.getStatus())).count(),
                all.size(), done, all.stream().filter(task -> !PmSupport.closed(task.getStatus())).count(), overdue,
                average, rate, utilization, months(all),
                counts(all.stream().map(PmTask::getStatus).toList(), null),
                counts(all.stream().map(PmTask::getPriority).toList(), null),
                categories.entrySet().stream().map(entry -> new NamedCount(entry.getKey(), entry.getValue(), "#FF8A00")).toList(),
                projects.stream().map(project -> new NamedCount(project.getName(), spent(project, expenses).longValue(), project.getColor())).toList(),
                List.of(new NamedCount("Overdue", overdue, "#E5484D"), new NamedCount("Completed", done, "#16A36A"))
        );
    }

    @Transactional(readOnly = true)
    public ReportTable report(UserEntity user, UUID projectId) {
        List<String> columns = List.of("Project", "Category", "Start", "Deadline", "Priority", "Status", "Progress", "Budget", "Spent");
        List<PmTask> all = tasks.all(user);
        List<PmExpense> expenses = expenseRepository.findByProject_User_Id(user.getId());
        List<List<String>> rows = new ArrayList<>();
        List<String> rowIds = new ArrayList<>();
        List<String> rowKinds = new ArrayList<>();
        for (PmProject project : projectRepository.findByUser_IdOrderByUpdatedAtDesc(user.getId())) {
            if (projectId != null && !project.getId().equals(projectId)) {
                continue;
            }
            rows.add(List.of(
                    project.getName(),
                    project.getCategory() == null ? "" : project.getCategory().getName(),
                    String.valueOf(project.getStartDate()),
                    String.valueOf(project.getDeadline()),
                    project.getPriority(),
                    project.getStatus(),
                    progress(project, all) + "%",
                    project.getEstimatedBudget().toPlainString(),
                    spent(project, expenses).toPlainString()
            ));
            rowIds.add(project.getId().toString());
            rowKinds.add("PROJECT");
        }
        return new ReportTable("Project report", "NAD", columns, rows, List.of(), rowIds, rowKinds);
    }

    @Transactional(readOnly = true)
    public List<CalendarEvent> calendar(UserEntity user, LocalDate from, LocalDate to) {
        List<CalendarEvent> events = new ArrayList<>();
        for (PmProject project : projectRepository.findByUser_IdOrderByUpdatedAtDesc(user.getId())) {
            if (inside(project.getStartDate(), from, to)) {
                events.add(new CalendarEvent("PROJECT_START", project.getStartDate(), project.getName() + " starts", project.getId(), null, null, false, project.getColor()));
            }
            if (inside(project.getDeadline(), from, to)) {
                events.add(new CalendarEvent("PROJECT_DEADLINE", project.getDeadline(), project.getName() + " deadline", project.getId(), null, null, PmSupport.overdue(project.getDeadline(), project.getStatus()), "#E5484D"));
            }
        }
        for (PmTask task : tasks.all(user)) {
            if (inside(task.getDueDate(), from, to)) {
                events.add(new CalendarEvent("TASK", task.getDueDate(), task.getTitle(), task.getProject() == null ? null : task.getProject().getId(), task.getId(), null, PmSupport.overdue(task.getDueDate(), task.getStatus()), "#3986F7"));
            }
        }
        for (PmMilestone milestone : milestoneRepository.findByProject_User_Id(user.getId())) {
            if (inside(milestone.getTargetDate(), from, to)) {
                events.add(new CalendarEvent("MILESTONE", milestone.getTargetDate(), milestone.getName(), milestone.getProject().getId(), null, milestone.getId(), PmSupport.overdue(milestone.getTargetDate(), milestone.getStatus()), "#8957E5"));
            }
        }
        events.sort(Comparator.comparing(CalendarEvent::date, Comparator.nullsLast(Comparator.naturalOrder())));
        return events;
    }

    @Transactional(readOnly = true)
    public SearchResult search(UserEntity user, String q) {
        List<ProjectView> projects = list(user, q, null);
        List<TaskView> foundTasks = tasks.list(user, null, null, null, q, null, null, null, 0, 50).items();
        List<NoteView> notes = noteRepository.findAll().stream()
                .filter(note -> note.getProject().getUser().getId().equals(user.getId()))
                .filter(note -> q == null || contains(note.getTitle(), q) || contains(note.getContent(), q) || contains(note.getTags(), q))
                .map(this::noteView)
                .toList();
        return new SearchResult(projects, foundTasks, notes);
    }

    @Transactional(readOnly = true)
    public List<MilestoneView> milestones(UserEntity user, UUID projectId) {
        support.project(user, projectId);
        return milestoneRepository.findByProject_IdOrderByTargetDateAsc(projectId).stream().map(this::milestoneView).toList();
    }

    @Transactional
    public MilestoneView addMilestone(UserEntity user, UUID projectId, MilestoneRequest request) {
        PmProject project = support.project(user, projectId);
        PmMilestone milestone = new PmMilestone();
        milestone.setProject(project);
        fillMilestone(milestone, request);
        milestone = milestoneRepository.save(milestone);
        support.activity(user, project, null, "MILESTONE_UPDATED", "Milestone added: " + milestone.getName());
        return milestoneView(milestone);
    }

    @Transactional
    public MilestoneView updateMilestone(UserEntity user, UUID id, MilestoneRequest request) {
        PmMilestone milestone = milestoneRepository.findByIdAndProject_User_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Milestone not found"));
        fillMilestone(milestone, request);
        if ("COMPLETED".equals(milestone.getStatus()) && milestone.getCompletedOn() == null) {
            milestone.setCompletedOn(LocalDate.now());
            support.activity(user, milestone.getProject(), null, "MILESTONE_COMPLETED", "Milestone completed: " + milestone.getName());
        }
        return milestoneView(milestone);
    }

    @Transactional
    public void deleteMilestone(UserEntity user, UUID id) {
        PmMilestone milestone = milestoneRepository.findByIdAndProject_User_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Milestone not found"));
        milestoneRepository.delete(milestone);
    }

    @Transactional(readOnly = true)
    public List<ExpenseView> expenses(UserEntity user, UUID projectId) {
        support.project(user, projectId);
        return expenseRepository.findByProject_IdOrderByTransactionDateDesc(projectId).stream().map(this::expenseView).toList();
    }

    @Transactional
    public ExpenseView addExpense(UserEntity user, UUID projectId, ExpenseRequest request) {
        PmProject project = support.project(user, projectId);
        PmExpense expense = new PmExpense();
        expense.setProject(project);
        fillExpense(expense, request);
        if (Boolean.TRUE.equals(request.linkToPersonalFinance())) {
            expense.setFinanceExpenseId(linkFinance(user, expense));
        }
        expense = expenseRepository.save(expense);
        support.activity(user, project, null, "EXPENSE_RECORDED", "Project expense recorded: " + expense.getDescription());
        return expenseView(expense);
    }

    @Transactional
    public ExpenseView updateExpense(UserEntity user, UUID id, ExpenseRequest request) {
        PmExpense expense = expenseRepository.findByIdAndProject_User_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Project expense not found"));
        if (expense.getFinanceExpenseId() != null) {
            throw ApiException.badRequest("This expense is linked to personal finance. Remove it and record a new one if the amount must change.");
        }
        fillExpense(expense, request);
        return expenseView(expense);
    }

    @Transactional
    public void deleteExpense(UserEntity user, UUID id) {
        PmExpense expense = expenseRepository.findByIdAndProject_User_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Project expense not found"));
        expenseRepository.delete(expense);
    }

    @Transactional(readOnly = true)
    public List<NoteView> notes(UserEntity user, UUID projectId) {
        support.project(user, projectId);
        return noteRepository.findByProject_IdOrderByUpdatedAtDesc(projectId).stream().map(this::noteView).toList();
    }

    @Transactional
    public NoteView addNote(UserEntity user, UUID projectId, NoteRequest request) {
        PmProject project = support.project(user, projectId);
        PmNote note = new PmNote();
        note.setProject(project);
        fillNote(user, note, request);
        note = noteRepository.save(note);
        support.activity(user, project, note.getTask() == null ? null : note.getTask().getId(), "NOTE_CREATED", "Note added: " + note.getTitle());
        return noteView(note);
    }

    @Transactional
    public NoteView updateNote(UserEntity user, UUID id, NoteRequest request) {
        PmNote note = noteRepository.findByIdAndProject_User_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Note not found"));
        fillNote(user, note, request);
        return noteView(note);
    }

    @Transactional
    public void deleteNote(UserEntity user, UUID id) {
        PmNote note = noteRepository.findByIdAndProject_User_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Note not found"));
        noteRepository.delete(note);
    }

    @Transactional(readOnly = true)
    public List<ActivityView> activities(UserEntity user, UUID projectId) {
        support.project(user, projectId);
        return activityRepository.findTop100ByProject_IdOrderByCreatedAtDesc(projectId).stream().map(this::activity).toList();
    }

    private void fill(UserEntity user, PmProject project, ProjectRequest request) {
        project.setName(request.name().trim());
        project.setDescription(PmSupport.blankToNull(request.description()));
        project.setColor(request.color() == null || request.color().isBlank() ? "#FF8A00" : request.color().trim());
        project.setIcon(request.icon() == null || request.icon().isBlank() ? "folder" : request.icon().trim());
        project.setStartDate(request.startDate());
        project.setDeadline(request.deadline());
        project.setPriority(PmSupport.code(request.priority(), PmSupport.PROJECT_PRIORITIES, "priority"));
        project.setStatus(PmSupport.code(request.status(), PmSupport.PROJECT_STATUSES, "status"));
        project.setArchived("ARCHIVED".equals(project.getStatus()));
        project.setEstimatedBudget(Money.scale(request.estimatedBudget()));
        project.setCurrency(request.currency() == null || request.currency().isBlank() ? "NAD" : request.currency().trim().toUpperCase(Locale.ROOT));
        project.setNotes(PmSupport.blankToNull(request.notes()));
        project.setObjectives(PmSupport.blankToNull(request.objectives()));
        if (request.categoryId() != null) {
            project.setCategory(categoryRepository.findByIdAndUser_Id(request.categoryId(), user.getId()).orElseThrow(() -> ApiException.badRequest("Choose a category")));
        } else if (request.categoryName() != null && !request.categoryName().isBlank()) {
            project.setCategory(addCategory(user, request.categoryName()));
        }
    }

    private void replaceTags(UserEntity user, PmProject project, List<String> tags) {
        if (project.getId() != null) {
            tagLinkRepository.deleteByProject_Id(project.getId());
            tagLinkRepository.flush();
        }
        if (tags == null) {
            return;
        }
        for (String raw : tags) {
            if (raw == null || raw.isBlank()) {
                continue;
            }
            String name = raw.trim();
            PmTag tag = tagRepository.findByUser_IdAndNameIgnoreCase(user.getId(), name).orElseGet(() -> {
                PmTag created = new PmTag();
                created.setUser(user);
                created.setName(name);
                return tagRepository.save(created);
            });
            PmTagLink link = new PmTagLink();
            link.setProject(project);
            link.setTag(tag);
            tagLinkRepository.save(link);
        }
    }

    private ProjectView view(PmProject project, List<PmTask> all, List<PmExpense> expenses) {
        List<PmTask> mine = all.stream().filter(task -> task.getProject() != null && task.getProject().getId().equals(project.getId())).toList();
        int completed = (int) mine.stream().filter(task -> "COMPLETED".equals(task.getStatus())).count();
        BigDecimal spent = spent(project, expenses);
        BigDecimal budget = Money.scale(project.getEstimatedBudget());
        BigDecimal remaining = budget.subtract(spent);
        BigDecimal utilization = budget.signum() == 0 ? BigDecimal.ZERO : spent.multiply(new BigDecimal("100")).divide(budget, 2, RoundingMode.HALF_UP);
        List<String> tags = project.getId() == null ? List.of() : tagLinkRepository.findByProject_Id(project.getId()).stream().map(link -> link.getTag().getName()).toList();
        return new ProjectView(
                project.getId(), project.getName(), project.getDescription(),
                project.getCategory() == null ? null : project.getCategory().getId(),
                project.getCategory() == null ? null : project.getCategory().getName(),
                project.getColor(), project.getIcon(), project.getStartDate(), project.getDeadline(),
                project.getPriority(), project.getStatus(), budget, spent, remaining, utilization, project.getCurrency(),
                project.getNotes(), project.getObjectives(), tags, project.isArchived(), progress(project, mine),
                mine.size(), completed, PmSupport.overdue(project.getDeadline(), project.getStatus())
        );
    }

    private BigDecimal progress(PmProject project, List<PmTask> all) {
        List<PmTask> mine = all.stream().filter(task -> task.getProject() != null && project.getId().equals(task.getProject().getId())).toList();
        if (mine.isEmpty()) {
            return "COMPLETED".equals(project.getStatus()) ? new BigDecimal("100.00") : BigDecimal.ZERO;
        }
        return mine.stream().map(PmTask::getProgressPercent).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(BigDecimal.valueOf(mine.size()), 2, RoundingMode.HALF_UP);
    }

    private BigDecimal spent(PmProject project, List<PmExpense> expenses) {
        return Money.scale(expenses.stream().filter(item -> item.getProject().getId().equals(project.getId())).map(PmExpense::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private void fillMilestone(PmMilestone milestone, MilestoneRequest request) {
        milestone.setName(request.name().trim());
        milestone.setDescription(PmSupport.blankToNull(request.description()));
        milestone.setTargetDate(request.targetDate());
        milestone.setNotes(PmSupport.blankToNull(request.notes()));
        milestone.setStatus(request.status() == null || request.status().isBlank() ? "PLANNING" : PmSupport.code(request.status(), PmSupport.PROJECT_STATUSES, "status"));
    }

    private MilestoneView milestoneView(PmMilestone milestone) {
        return new MilestoneView(milestone.getId(), milestone.getProject().getId(), milestone.getName(), milestone.getDescription(), milestone.getTargetDate(), milestone.getStatus(), milestone.getCompletedOn(), milestone.getNotes(), 0);
    }

    private void fillExpense(PmExpense expense, ExpenseRequest request) {
        expense.setDescription(request.description().trim());
        expense.setAmount(Money.scale(request.amount()));
        expense.setCurrency(request.currency() == null ? "NAD" : request.currency().toUpperCase(Locale.ROOT));
        expense.setCategory(PmSupport.blankToNull(request.category()));
        expense.setTransactionDate(request.transactionDate() == null ? LocalDate.now() : request.transactionDate());
        expense.setPaymentMethod(request.paymentMethod() == null || request.paymentMethod().isBlank() ? "OTHER" : request.paymentMethod().trim().toUpperCase(Locale.ROOT));
        expense.setNotes(PmSupport.blankToNull(request.notes()));
    }

    private ExpenseView expenseView(PmExpense expense) {
        return new ExpenseView(expense.getId(), expense.getDescription(), expense.getAmount(), expense.getCurrency(), expense.getCategory(), expense.getTransactionDate(), expense.getPaymentMethod(), expense.getNotes(), expense.getFinanceExpenseId());
    }

    private UUID linkFinance(UserEntity user, PmExpense expense) {
        ExpenseCategory category = financeCategoryRepository.findByUser_IdOrderBySortOrderAscNameAsc(user.getId()).stream()
                .filter(item -> item.getName().equalsIgnoreCase("Projects"))
                .findFirst()
                .orElseGet(() -> {
                    expenseService.createCategory(user, new CategoryRequest("Projects", "work", "#FF8A00"));
                    return financeCategoryRepository.findByUser_IdOrderBySortOrderAscNameAsc(user.getId()).stream()
                            .filter(item -> item.getName().equalsIgnoreCase("Projects"))
                            .findFirst()
                            .orElseThrow(() -> ApiException.badRequest("Could not create the Projects expense category"));
                });
        PaymentMethod method;
        try {
            method = PaymentMethod.valueOf(expense.getPaymentMethod());
        } catch (Exception error) {
            method = PaymentMethod.OTHER;
        }
        var created = expenseService.create(user, new ExpenseCreateRequest(
                expense.getDescription(), category.getId(), expense.getAmount(), expense.getCurrency(), method,
                expense.getTransactionDate(), false, null, null, null, null, null, null,
                "Project expense", expense.getNotes()
        ));
        for (ExpenseTransaction transaction : financeTransactionRepository.findByExpense_IdAndUser_Id(created.id(), user.getId())) {
            transaction.setStatus(ExpenseStatus.PAID);
            transaction.setPaidAt(java.time.Instant.now());
        }
        return created.id();
    }

    private void fillNote(UserEntity user, PmNote note, NoteRequest request) {
        note.setTitle(request.title().trim());
        note.setContent(request.content().trim());
        note.setTags(PmSupport.clip(request.tags(), 500));
        note.setTask(request.taskId() == null ? null : support.task(user, request.taskId()));
    }

    private NoteView noteView(PmNote note) {
        return new NoteView(note.getId(), note.getTask() == null ? null : note.getTask().getId(), note.getTitle(), note.getContent(), note.getTags(),
                note.getCreatedAt() == null ? null : note.getCreatedAt().toString(),
                note.getUpdatedAt() == null ? null : note.getUpdatedAt().toString());
    }

    private ActivityView activity(PmActivity activity) {
        return new ActivityView(activity.getId(), activity.getAction(), activity.getDescription(),
                activity.getCreatedAt() == null ? null : activity.getCreatedAt().toString(),
                activity.getProject() == null ? null : activity.getProject().getId(),
                activity.getProject() == null ? null : activity.getProject().getName(),
                activity.getTaskId());
    }

    private List<NamedCount> counts(List<String> values, String color) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (String value : values) {
            map.merge(value, 1L, Long::sum);
        }
        return map.entrySet().stream().map(entry -> new NamedCount(entry.getKey(), entry.getValue(), color == null ? "#FF8A00" : color)).toList();
    }

    private List<MonthCount> months(List<PmTask> all) {
        List<MonthCount> points = new ArrayList<>();
        YearMonth cursor = YearMonth.now().minusMonths(5);
        for (int i = 0; i < 6; i++) {
            YearMonth month = cursor.plusMonths(i);
            long completed = all.stream().filter(task -> "COMPLETED".equals(task.getStatus()) && task.getCompletedAt() != null && YearMonth.from(task.getCompletedAt().atZone(java.time.ZoneOffset.UTC)).equals(month)).count();
            long overdue = all.stream().filter(task -> task.getDueDate() != null && YearMonth.from(task.getDueDate()).equals(month) && PmSupport.overdue(task.getDueDate(), task.getStatus())).count();
            points.add(new MonthCount(month.toString(), completed, overdue));
        }
        return points;
    }

    private boolean inside(LocalDate date, LocalDate from, LocalDate to) {
        if (date == null) {
            return false;
        }
        if (from != null && date.isBefore(from)) {
            return false;
        }
        return to == null || !date.isAfter(to);
    }

    private boolean contains(String value, String q) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT));
    }
}
