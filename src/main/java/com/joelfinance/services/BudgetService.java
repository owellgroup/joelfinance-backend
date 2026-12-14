package com.joelfinance.services;

import com.joelfinance.dto.Contracts.BudgetRow;
import com.joelfinance.dto.Contracts.BudgetUpsert;
import com.joelfinance.entities.ExpenseCategory;
import com.joelfinance.entities.ExpenseTransaction;
import com.joelfinance.entities.MonthlyBudget;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.enums.ExpenseStatus;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.ExpenseCategoryRepository;
import com.joelfinance.repositories.ExpenseTransactionRepository;
import com.joelfinance.repositories.MonthlyBudgetRepository;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class BudgetService {
    private final MonthlyBudgetRepository budgetRepository;
    private final ExpenseCategoryRepository categoryRepository;
    private final ExpenseTransactionRepository transactionRepository;
    private final AuditService auditService;

    public BudgetService(
            MonthlyBudgetRepository budgetRepository,
            ExpenseCategoryRepository categoryRepository,
            ExpenseTransactionRepository transactionRepository,
            AuditService auditService
    ) {
        this.budgetRepository = budgetRepository;
        this.categoryRepository = categoryRepository;
        this.transactionRepository = transactionRepository;
        this.auditService = auditService;
    }

    @Transactional
    public List<BudgetRow> list(UserEntity user, int year, int month) {
        YearMonth period = YearMonth.of(year, month);
        List<ExpenseTransaction> transactions = transactionRepository.findByUser_IdAndOccurrenceDateBetweenOrderByOccurrenceDateAsc(
                user.getId(), period.atDay(1), period.atEndOfMonth());
        List<BudgetRow> rows = new ArrayList<>();
        for (ExpenseCategory category : categoryRepository.findByUser_IdOrderBySortOrderAscNameAsc(user.getId())) {
            if (!category.isActive()) {
                continue;
            }
            MonthlyBudget budget = budgetRepository.findByUser_IdAndCategory_IdAndYearAndMonth(user.getId(), category.getId(), year, month).orElse(null);
            BigDecimal spent = transactions.stream()
                    .filter(tx -> tx.getCategory().getId().equals(category.getId()) && tx.getStatus() != ExpenseStatus.SKIPPED)
                    .map(ExpenseTransaction::getAmount)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            BigDecimal limit = budget == null ? BigDecimal.ZERO : budget.getAmount();
            rows.add(new BudgetRow(
                    budget == null ? null : budget.getId(),
                    category.getId(),
                    category.getName(),
                    category.getIcon(),
                    category.getColor(),
                    Money.scale(limit),
                    Money.scale(spent),
                    Money.scale(limit.subtract(spent)),
                    FinanceCalculationService.percent(spent, limit)
            ));
        }
        return rows;
    }

    @Transactional
    public BudgetRow upsert(UserEntity user, BudgetUpsert request) {
        ExpenseCategory category = categoryRepository.findByIdAndUser_Id(request.categoryId(), user.getId())
                .orElseThrow(() -> ApiException.badRequest("Choose a valid category"));
        MonthlyBudget budget = budgetRepository.findByUser_IdAndCategory_IdAndYearAndMonth(
                user.getId(), category.getId(), request.year(), request.month()).orElseGet(MonthlyBudget::new);
        budget.setUser(user);
        budget.setCategory(category);
        budget.setYear(request.year());
        budget.setMonth(request.month());
        budget.setAmount(Money.scale(request.amount()));
        budget.setNotes(request.notes());
        budgetRepository.save(budget);
        auditService.log(user, "UPSERT", "BUDGET", budget.getId(), category.getName());
        return list(user, request.year(), request.month()).stream()
                .filter(row -> category.getId().equals(row.categoryId()))
                .findFirst()
                .orElseThrow();
    }

    @Transactional
    public void delete(UserEntity user, UUID id) {
        MonthlyBudget budget = budgetRepository.findByIdAndUser_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Budget not found"));
        budgetRepository.delete(budget);
    }
}
