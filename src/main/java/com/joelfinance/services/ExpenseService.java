package com.joelfinance.services;

import com.joelfinance.dto.Contracts.CashPosition;
import com.joelfinance.dto.Contracts.CategoryRequest;
import com.joelfinance.dto.Contracts.CategoryView;
import com.joelfinance.dto.Contracts.ExpenseBundle;
import com.joelfinance.dto.Contracts.ExpenseCreateRequest;
import com.joelfinance.dto.Contracts.ExpenseUpdate;
import com.joelfinance.dto.Contracts.ExpenseView;
import com.joelfinance.dto.Contracts.LedgerRow;
import com.joelfinance.dto.Contracts.PayRequest;
import com.joelfinance.dto.Contracts.ScheduleUpdate;
import com.joelfinance.entities.Expense;
import com.joelfinance.entities.ExpenseCategory;
import com.joelfinance.entities.ExpenseSchedule;
import com.joelfinance.entities.ExpenseTransaction;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.enums.ChangeScope;
import com.joelfinance.enums.ExpenseStatus;
import com.joelfinance.enums.Frequency;
import com.joelfinance.enums.PaymentMethod;
import com.joelfinance.enums.ScheduleStatus;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.entities.PmExpense;
import com.joelfinance.repositories.ExpenseCategoryRepository;
import com.joelfinance.repositories.ExpenseRepository;
import com.joelfinance.repositories.ExpenseScheduleRepository;
import com.joelfinance.repositories.ExpenseTransactionRepository;
import com.joelfinance.repositories.PmExpenseRepository;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
public class ExpenseService {
    private final ExpenseRepository expenseRepository;
    private final ExpenseScheduleRepository scheduleRepository;
    private final ExpenseTransactionRepository transactionRepository;
    private final ExpenseCategoryRepository categoryRepository;
    private final RecurrenceService recurrenceService;
    private final AuditService auditService;
    private final PmExpenseRepository projectExpenseRepository;
    private final FinanceCalculationService calculationService;

    public ExpenseService(
            ExpenseRepository expenseRepository,
            ExpenseScheduleRepository scheduleRepository,
            ExpenseTransactionRepository transactionRepository,
            ExpenseCategoryRepository categoryRepository,
            RecurrenceService recurrenceService,
            AuditService auditService,
            PmExpenseRepository projectExpenseRepository,
            FinanceCalculationService calculationService
    ) {
        this.expenseRepository = expenseRepository;
        this.scheduleRepository = scheduleRepository;
        this.transactionRepository = transactionRepository;
        this.categoryRepository = categoryRepository;
        this.recurrenceService = recurrenceService;
        this.auditService = auditService;
        this.projectExpenseRepository = projectExpenseRepository;
        this.calculationService = calculationService;
    }

    @Transactional(readOnly = true)
    public List<CategoryView> categories(UserEntity user) {
        return categoryRepository.findByUser_IdOrderBySortOrderAscNameAsc(user.getId()).stream()
                .filter(ExpenseCategory::isActive)
                .map(this::categoryView)
                .toList();
    }

    @Transactional
    public CategoryView createCategory(UserEntity user, CategoryRequest request) {
        if (categoryRepository.existsByUser_IdAndNameIgnoreCase(user.getId(), request.name().trim())) {
            throw ApiException.conflict("A category with that name already exists");
        }
        ExpenseCategory category = new ExpenseCategory();
        category.setUser(user);
        category.setName(request.name().trim());
        category.setIcon(request.icon() == null || request.icon().isBlank() ? "category" : request.icon());
        category.setColor(request.color() == null || request.color().isBlank() ? "#FF8A00" : request.color());
        category.setSystemCategory(false);
        category.setActive(true);
        category.setSortOrder(100);
        category = categoryRepository.save(category);
        auditService.log(user, "CREATE", "EXPENSE_CATEGORY", category.getId(), category.getName());
        return categoryView(category);
    }

    @Transactional
    public CategoryView updateCategory(UserEntity user, UUID id, CategoryRequest request) {
        ExpenseCategory category = categoryRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Category not found"));
        category.setName(request.name().trim());
        if (request.icon() != null && !request.icon().isBlank()) {
            category.setIcon(request.icon());
        }
        if (request.color() != null && !request.color().isBlank()) {
            category.setColor(request.color());
        }
        auditService.log(user, "UPDATE", "EXPENSE_CATEGORY", category.getId(), category.getName());
        return categoryView(category);
    }

    @Transactional
    public void deleteCategory(UserEntity user, UUID id) {
        ExpenseCategory category = categoryRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Category not found"));
        if (expenseRepository.countByCategory_Id(id) > 0) {
            category.setActive(false);
            return;
        }
        categoryRepository.delete(category);
    }

    @Transactional
    public ExpenseView create(UserEntity user, ExpenseCreateRequest request) {
        ExpenseCategory category = categoryRepository.findByIdAndUser_Id(request.categoryId(), user.getId())
                .orElseThrow(() -> ApiException.badRequest("Choose a valid category"));
        Expense expense = new Expense();
        expense.setUser(user);
        expense.setCategory(category);
        expense.setName(request.name().trim());
        expense.setAmount(Money.scale(request.amount()));
        expense.setCurrency(request.currency().toUpperCase());
        expense.setPaymentMethod(request.paymentMethod());
        expense.setDescription(request.description());
        expense.setRecurring(request.recurring());
        expense.setActive(true);
        expense.setNotes(request.notes());
        expense = expenseRepository.save(expense);
        ExpenseSchedule schedule = null;
        if (request.recurring()) {
            schedule = new ExpenseSchedule();
            schedule.setExpense(expense);
            schedule.setFrequency(request.frequency() == null ? Frequency.MONTHLY : request.frequency());
            schedule.setAmount(expense.getAmount());
            schedule.setCurrency(expense.getCurrency());
            schedule.setPaymentMethod(expense.getPaymentMethod());
            schedule.setStartDate(request.paymentDate());
            schedule.setEndDate(request.endDate());
            schedule.setStatus(ScheduleStatus.ACTIVE);
            schedule.setDayOfMonth(request.paymentDay() == null ? request.paymentDate().getDayOfMonth() : request.paymentDay());
            schedule.setSecondDayOfMonth(request.secondPaymentDay());
            schedule.setDayOfWeek(request.dayOfWeek() == null ? request.paymentDate().getDayOfWeek().getValue() : request.dayOfWeek());
            schedule.setIntervalDays(request.intervalDays());
            schedule = scheduleRepository.save(schedule);
            generateExpenseLater(schedule.getId());
        } else {
            ExpenseTransaction tx = new ExpenseTransaction();
            tx.setUser(user);
            tx.setExpense(expense);
            tx.setCategory(category);
            tx.setOccurrenceDate(request.paymentDate());
            tx.setAmount(expense.getAmount());
            tx.setCurrency(expense.getCurrency());
            tx.setPaymentMethod(expense.getPaymentMethod());
            tx.setDescription(expense.getName());
            tx.setNotes(request.notes());
            tx.setOverridden(false);
            tx.setStatus(statusFor(request.paymentDate()));
            transactionRepository.save(tx);
        }
        auditService.log(user, "CREATE", "EXPENSE", expense.getId(), expense.getName());
        return toView(expense, schedule);
    }

    @Transactional(readOnly = true)
    public ExpenseBundle list(UserEntity user, LocalDate from, LocalDate to) {
        List<ExpenseView> expenses = expenseRepository.findByUser_IdOrderByNameAsc(user.getId()).stream()
                .filter(Expense::isActive)
                .map(expense -> toView(expense, activeSchedule(expense.getId())))
                .toList();
        List<LedgerRow> transactions = transactionRepository
                .findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(user.getId(), from, to).stream()
                .filter(tx -> tx.getStatus() != ExpenseStatus.SKIPPED)
                .map(this::row)
                .toList();
        CashPosition position = calculationService.position(user, from, to);
        return new ExpenseBundle(expenses, transactions, categories(user), position);
    }

    @Transactional
    public ExpenseView updateSchedule(UserEntity user, UUID expenseId, ScheduleUpdate request) {
        Expense expense = owned(user, expenseId);
        ExpenseSchedule schedule = activeSchedule(expense.getId());
        if (request.name() != null && !request.name().isBlank()) {
            expense.setName(request.name().trim());
        }
        if (request.notes() != null) {
            expense.setNotes(request.notes());
        }
        if (request.amount() != null) {
            expense.setAmount(Money.scale(request.amount()));
            if (schedule != null) {
                schedule.setAmount(expense.getAmount());
                applyFuture(schedule, LocalDate.now());
            }
        }
        if (request.endDate() != null && schedule != null) {
            schedule.setEndDate(request.endDate());
        }
        if (request.status() != null && schedule != null) {
            ScheduleStatus status = ScheduleStatus.valueOf(request.status().trim().toUpperCase());
            schedule.setStatus(status);
            if (status == ScheduleStatus.TERMINATED) {
                schedule.setEndDate(LocalDate.now());
                expense.setActive(false);
            }
            if (status == ScheduleStatus.ACTIVE) {
                expense.setActive(true);
                generateExpenseLater(schedule.getId());
            }
        }
        auditService.log(user, "UPDATE", "EXPENSE", expense.getId(), expense.getName());
        return toView(expense, schedule);
    }

    @Transactional
    public void deleteExpense(UserEntity user, UUID expenseId) {
        Expense expense = owned(user, expenseId);
        for (PmExpense linked : projectExpenseRepository.findByFinanceExpenseId(expense.getId())) {
            linked.setFinanceExpenseId(null);
        }
        transactionRepository.deleteByExpense_Id(expense.getId());
        scheduleRepository.deleteAll(scheduleRepository.findByExpense_Id(expense.getId()));
        expenseRepository.delete(expense);
        auditService.log(user, "DELETE", "EXPENSE", expenseId, expense.getName());
    }

    @Transactional
    public LedgerRow updateTransaction(UserEntity user, UUID id, ExpenseUpdate request) {
        ExpenseTransaction tx = transactionRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Expense transaction not found"));
        tx.setAmount(Money.scale(request.amount()));
        if (request.description() != null && !request.description().isBlank()) {
            tx.setDescription(request.description().trim());
        }
        tx.setNotes(request.notes());
        if (request.paymentMethod() != null) {
            tx.setPaymentMethod(request.paymentMethod());
        }
        if (request.scope() == ChangeScope.THIS_ONLY || tx.getSchedule() == null) {
            tx.setOverridden(true);
        } else {
            ExpenseSchedule schedule = tx.getSchedule();
            schedule.setAmount(tx.getAmount());
            tx.getExpense().setAmount(tx.getAmount());
            if (request.paymentMethod() != null) {
                schedule.setPaymentMethod(request.paymentMethod());
            }
            LocalDate from = request.scope() == ChangeScope.ALL_FUTURE ? LocalDate.now() : tx.getOccurrenceDate();
            applyFuture(schedule, from);
            tx.setOverridden(false);
        }
        auditService.log(user, "UPDATE", "EXPENSE_TRANSACTION", tx.getId(), tx.getDescription());
        return row(tx);
    }

    @Transactional
    public LedgerRow pay(UserEntity user, UUID id, PayRequest request) {
        ExpenseTransaction tx = transactionRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Expense transaction not found"));
        if (tx.getStatus() == ExpenseStatus.SKIPPED) {
            throw ApiException.badRequest("This expense occurrence was removed");
        }
        tx.setStatus(ExpenseStatus.PAID);
        tx.setPaidAt(Instant.now());
        if (request != null && request.paymentMethod() != null) {
            tx.setPaymentMethod(request.paymentMethod());
        }
        auditService.log(user, "PAY", "EXPENSE_TRANSACTION", tx.getId(), tx.getDescription());
        return row(tx);
    }

    @Transactional
    public void skip(UserEntity user, UUID id) {
        ExpenseTransaction tx = transactionRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Expense transaction not found"));
        if (tx.getSchedule() == null) {
            Expense expense = tx.getExpense();
            transactionRepository.delete(tx);
            if (expense != null && !expense.isRecurring()) {
                scheduleRepository.deleteAll(scheduleRepository.findByExpense_Id(expense.getId()));
                expenseRepository.delete(expense);
            }
        } else {
            tx.setStatus(ExpenseStatus.SKIPPED);
            tx.setOverridden(true);
        }
        auditService.log(user, "DELETE", "EXPENSE_TRANSACTION", tx.getId(), tx.getDescription());
    }

    private void applyFuture(ExpenseSchedule schedule, LocalDate from) {
        transactionRepository.findBySchedule_IdAndOccurrenceDateGreaterThanEqualAndOverriddenFalseAndStatusIn(
                schedule.getId(), from, recurrenceService.openExpenseStatuses()
        ).forEach(item -> {
            item.setAmount(schedule.getAmount());
            item.setPaymentMethod(schedule.getPaymentMethod());
        });
    }

    private void generateExpenseLater(UUID scheduleId) {
        if (scheduleId == null) {
            return;
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    recurrenceService.generateExpenseById(scheduleId);
                }
            });
        } else {
            recurrenceService.generateExpenseById(scheduleId);
        }
    }

    private Expense owned(UserEntity user, UUID id) {
        return expenseRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Expense not found"));
    }

    private ExpenseSchedule activeSchedule(UUID expenseId) {
        return scheduleRepository.findByExpense_Id(expenseId).stream()
                .filter(item -> item.getStatus() != ScheduleStatus.TERMINATED)
                .max(Comparator.comparing(ExpenseSchedule::getStartDate))
                .orElse(null);
    }

    private ExpenseStatus statusFor(LocalDate date) {
        LocalDate today = LocalDate.now();
        if (date.isAfter(today)) {
            return ExpenseStatus.EXPECTED;
        }
        if (date.isEqual(today)) {
            return ExpenseStatus.DUE;
        }
        return ExpenseStatus.OVERDUE;
    }

    private ExpenseView toView(Expense expense, ExpenseSchedule schedule) {
        return new ExpenseView(
                expense.getId(),
                schedule == null ? null : schedule.getId(),
                expense.getCategory().getId(),
                expense.getName(),
                expense.getCategory().getName(),
                expense.getCategory().getColor(),
                schedule == null ? expense.getAmount() : schedule.getAmount(),
                expense.getCurrency(),
                (schedule == null ? expense.getPaymentMethod() : schedule.getPaymentMethod()).name(),
                expense.isRecurring(),
                schedule == null ? null : schedule.getFrequency().name(),
                schedule == null ? "ONE_TIME" : schedule.getStatus().name(),
                schedule == null ? null : schedule.getDayOfMonth(),
                schedule == null ? null : schedule.getStartDate(),
                schedule == null ? null : schedule.getEndDate(),
                expense.getDescription(),
                expense.getNotes()
        );
    }

    private LedgerRow row(ExpenseTransaction tx) {
        return new LedgerRow(tx.getId(), "EXPENSE", tx.getOccurrenceDate(), tx.getDescription(), tx.getCategory().getName(),
                BigDecimal.ZERO, tx.getAmount(), tx.getStatus().name(), BigDecimal.ZERO, tx.getCurrency(), tx.getCategory().getId(),
                tx.getExpense() == null ? null : tx.getExpense().getId());
    }

    private CategoryView categoryView(ExpenseCategory category) {
        return new CategoryView(category.getId(), category.getName(), category.getIcon(), category.getColor(),
                category.isSystemCategory(), category.isActive());
    }

    @Transactional
    public void seedDefaults(UserEntity user) {
        if (categoryRepository.countByUser_Id(user.getId()) > 0) {
            return;
        }
        int order = 0;
        for (String[] category : DEFAULT_CATEGORIES) {
            ExpenseCategory entity = new ExpenseCategory();
            entity.setUser(user);
            entity.setName(category[0]);
            entity.setIcon(category[1]);
            entity.setColor(category[2]);
            entity.setSystemCategory(true);
            entity.setActive(true);
            entity.setSortOrder(order++);
            categoryRepository.save(entity);
        }
    }

    public static final List<String[]> DEFAULT_CATEGORIES = List.of(
            new String[]{"Rent / Accommodation", "home", "#FF8A00"},
            new String[]{"Electricity", "bolt", "#F5A524"},
            new String[]{"Water", "water_drop", "#3986F7"},
            new String[]{"Internet", "wifi", "#8957E5"},
            new String[]{"Groceries", "shopping_cart", "#16A36A"},
            new String[]{"Transport", "directions_bus", "#3986F7"},
            new String[]{"Fuel", "local_gas_station", "#E5484D"},
            new String[]{"Vehicle Maintenance", "build", "#8957E5"},
            new String[]{"Insurance", "shield", "#16A36A"},
            new String[]{"Medical", "medical_services", "#E5484D"},
            new String[]{"Education", "school", "#3986F7"},
            new String[]{"Clothing", "checkroom", "#8957E5"},
            new String[]{"Entertainment", "movie", "#FF8A00"},
            new String[]{"Restaurants", "restaurant", "#E5484D"},
            new String[]{"Family Support", "family_restroom", "#16A36A"},
            new String[]{"Loans / Debt", "account_balance", "#111111"},
            new String[]{"Subscriptions", "subscriptions", "#8957E5"},
            new String[]{"Phone / Airtime", "smartphone", "#3986F7"},
            new String[]{"Personal Care", "spa", "#FF8A00"},
            new String[]{"Business Expenses", "work", "#111111"},
            new String[]{"Forex Expenses", "candlestick_chart", "#FF8A00"},
            new String[]{"Other", "category", "#6B7280"}
    );
}
