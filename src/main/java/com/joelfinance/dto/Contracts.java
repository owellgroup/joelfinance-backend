package com.joelfinance.dto;

import com.joelfinance.enums.ChangeScope;
import com.joelfinance.enums.Frequency;
import com.joelfinance.enums.GrowthMethod;
import com.joelfinance.enums.PaymentMethod;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class Contracts {
    private Contracts() {
    }

    public record LoginRequest(@NotBlank @Email String email, @NotBlank String password) {
    }

    public record UserView(UUID id, String email, String fullName, String currency, String theme) {
    }

    public record LoginResponse(String token, String tokenType, long expiresInMs, UserView user) {
    }

    public record PasswordChange(@NotBlank String currentPassword, @NotBlank @Size(min = 8, max = 100) String newPassword) {
    }

    public record SettingsView(String theme, String currency, String displayName, boolean autoConfirmIncome, boolean compactTables) {
    }

    public record SettingsUpdate(String theme, String currency, String displayName, Boolean autoConfirmIncome, Boolean compactTables) {
    }

    public record NamedAmount(String name, BigDecimal amount, String color) {
    }

    public record MonthPoint(String label, BigDecimal income, BigDecimal expense, BigDecimal cashFlow, BigDecimal savings) {
    }

    public record DatePoint(LocalDate date, BigDecimal balance, BigDecimal net) {
    }

    public record MonthlySummary(
            int year,
            int month,
            String currency,
            BigDecimal totalExpectedIncome,
            BigDecimal totalReceivedIncome,
            BigDecimal totalPaidExpenses,
            BigDecimal totalCommittedUnpaid,
            BigDecimal pocketAllocated,
            BigDecimal pocketSpent,
            BigDecimal pocketRemaining,
            BigDecimal savingsAllocated,
            BigDecimal savingsConfirmed,
            BigDecimal unallocated,
            BigDecimal actualCash,
            BigDecimal projectedRemaining,
            boolean setupCompleted
    ) {
    }

    public record LedgerRow(
            UUID id,
            String kind,
            LocalDate date,
            String description,
            String category,
            BigDecimal income,
            BigDecimal expense,
            String status,
            BigDecimal balance,
            String currency,
            UUID categoryId,
            UUID parentId
    ) {
    }

    public record LedgerPage(
            List<LedgerRow> items,
            int page,
            int size,
            long total,
            BigDecimal totalIncome,
            BigDecimal totalExpense,
            BigDecimal openingBalance,
            BigDecimal closingBalance
    ) {
    }

    public record FinanceOverview(
            MonthlySummary summary,
            List<MonthPoint> incomeVsExpenses,
            List<NamedAmount> expenseBreakdown,
            List<MonthPoint> cashFlow,
            NamedAmount pocket,
            List<GoalView> savings,
            List<UpcomingItem> upcomingIncome,
            List<UpcomingItem> upcomingExpenses
    ) {
    }

    public record SetupRequest(
            @NotNull @DecimalMin("0.01") BigDecimal monthlyIncome,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @NotNull Frequency frequency,
            @NotNull LocalDate paymentDate,
            Integer secondPaymentDay,
            Integer intervalDays,
            boolean fixed,
            boolean autoConfirm,
            @NotNull @DecimalMin("0.00") BigDecimal pocketMoney,
            @NotNull @DecimalMin("0.00") BigDecimal monthlySavings,
            String incomeName
    ) {
    }

    public record ProfileView(
            String currency,
            BigDecimal monthlyIncome,
            String frequency,
            Integer paymentDay,
            Integer secondPaymentDay,
            boolean fixed,
            BigDecimal pocketMoney,
            BigDecimal monthlySavings,
            boolean setupCompleted,
            boolean autoConfirmIncome
    ) {
    }

    public record IncomeCreateRequest(
            @NotBlank @Size(max = 160) String name,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @NotNull Frequency frequency,
            Integer paymentDay,
            Integer secondPaymentDay,
            @Min(1) @Max(7) Integer dayOfWeek,
            @Min(1) Integer intervalDays,
            @NotNull LocalDate startDate,
            LocalDate endDate,
            boolean autoConfirm,
            String notes
    ) {
    }

    public record IncomeSourceView(
            UUID id,
            UUID scheduleId,
            String name,
            BigDecimal amount,
            String currency,
            String frequency,
            String status,
            Integer paymentDay,
            Integer secondPaymentDay,
            Integer dayOfWeek,
            Integer intervalDays,
            LocalDate startDate,
            LocalDate endDate,
            LocalDate nextDate,
            boolean autoConfirm,
            String notes
    ) {
    }

    public record CashPosition(BigDecimal totalIncome, BigDecimal totalExpenses, BigDecimal remaining, String currency) {
    }

    public record IncomeBundle(List<IncomeSourceView> sources, List<LedgerRow> transactions, CashPosition position) {
        public IncomeBundle(List<IncomeSourceView> sources, List<LedgerRow> transactions) {
            this(sources, transactions, null);
        }
    }

    public record TransactionUpdate(
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            String description,
            String notes,
            @NotNull ChangeScope scope
    ) {
    }

    public record ScheduleUpdate(
            String status,
            BigDecimal amount,
            Boolean autoConfirm,
            LocalDate endDate,
            String name,
            String notes
    ) {
    }

    public record CategoryRequest(@NotBlank @Size(max = 120) String name, String icon, String color) {
    }

    public record CategoryView(UUID id, String name, String icon, String color, boolean systemCategory, boolean active) {
    }

    public record ExpenseCreateRequest(
            @NotBlank @Size(max = 160) String name,
            @NotNull UUID categoryId,
            @NotNull @DecimalMin("0.00") BigDecimal amount,
            @NotBlank @Size(min = 3, max = 3) String currency,
            @NotNull PaymentMethod paymentMethod,
            @NotNull LocalDate paymentDate,
            boolean recurring,
            Frequency frequency,
            Integer paymentDay,
            Integer secondPaymentDay,
            @Min(1) @Max(7) Integer dayOfWeek,
            @Min(1) Integer intervalDays,
            LocalDate endDate,
            String description,
            String notes
    ) {
    }

    public record ExpenseView(
            UUID id,
            UUID scheduleId,
            UUID categoryId,
            String name,
            String category,
            String categoryColor,
            BigDecimal amount,
            String currency,
            String paymentMethod,
            boolean recurring,
            String frequency,
            String status,
            Integer paymentDay,
            LocalDate startDate,
            LocalDate endDate,
            String description,
            String notes
    ) {
    }

    public record ExpenseBundle(List<ExpenseView> expenses, List<LedgerRow> transactions, List<CategoryView> categories, CashPosition position) {
        public ExpenseBundle(List<ExpenseView> expenses, List<LedgerRow> transactions, List<CategoryView> categories) {
            this(expenses, transactions, categories, null);
        }
    }

    public record ExpenseUpdate(
            @NotNull @DecimalMin("0.00") BigDecimal amount,
            String description,
            String notes,
            PaymentMethod paymentMethod,
            @NotNull ChangeScope scope
    ) {
    }

    public record PayRequest(PaymentMethod paymentMethod, LocalDate paidDate) {
    }

    public record PocketTxn(UUID id, LocalDate date, String description, BigDecimal amount, String notes) {
    }

    public record PocketView(
            int year,
            int month,
            String currency,
            BigDecimal allocated,
            BigDecimal spent,
            BigDecimal remaining,
            List<PocketTxn> transactions
    ) {
    }

    public record AllocationRequest(
            @NotNull @DecimalMin("0.00") BigDecimal amount,
            @NotNull @Min(2000) Integer year,
            @NotNull @Min(1) @Max(12) Integer month,
            String notes
    ) {
    }

    public record SpendRequest(
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotBlank @Size(max = 200) String description,
            @NotNull LocalDate date,
            String notes
    ) {
    }

    public record GoalRequest(
            @NotBlank @Size(max = 160) String name,
            String accountName,
            @NotNull @DecimalMin("0.01") BigDecimal targetAmount,
            @DecimalMin("0.00") BigDecimal monthlyTarget,
            LocalDate targetDate,
            @Size(min = 3, max = 3) String currency,
            String notes
    ) {
    }

    public record ContributionRequest(
            @NotNull UUID goalId,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotNull LocalDate date,
            boolean confirmed,
            String notes
    ) {
    }

    public record ContributionView(UUID id, UUID goalId, LocalDate date, BigDecimal amount, boolean confirmed, String notes) {
    }

    public record GoalView(
            UUID id,
            String name,
            String accountName,
            BigDecimal targetAmount,
            BigDecimal monthlyTarget,
            BigDecimal confirmedAmount,
            BigDecimal pendingAmount,
            BigDecimal progressPercent,
            LocalDate targetDate,
            String currency,
            String status,
            String notes,
            List<ContributionView> contributions
    ) {
    }

    public record BudgetUpsert(
            @NotNull UUID categoryId,
            @NotNull Integer year,
            @NotNull @Min(1) @Max(12) Integer month,
            @NotNull @DecimalMin("0.00") BigDecimal amount,
            String notes
    ) {
    }

    public record BudgetRow(
            UUID id,
            UUID categoryId,
            String category,
            String icon,
            String color,
            BigDecimal budget,
            BigDecimal spent,
            BigDecimal remaining,
            BigDecimal progressPercent
    ) {
    }

    public record ForexAccountRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(min = 3, max = 3) String currency,
            @NotNull @DecimalMin("0.00") BigDecimal startingBalance,
            @NotNull LocalDate startingDate,
            String strategyName,
            @DecimalMin("0.00") BigDecimal dailyProfitTarget,
            @DecimalMin("0.00") BigDecimal dailyMaxLoss,
            @DecimalMin("0.00") BigDecimal weeklyProfitTarget,
            @DecimalMin("0.00") BigDecimal monthlyProfitTarget,
            @DecimalMin("0.00") BigDecimal annualProfitTarget,
            @Min(1) @Max(7) Integer tradingDaysPerWeek,
            GrowthMethod growthMethod,
            BigDecimal dailyGrowthPercent,
            BigDecimal ultimateTarget,
            BigDecimal reinvestPercent,
            BigDecimal savingsPercent,
            BigDecimal withdrawalPercent
    ) {
    }

    public record ForexAccountView(
            UUID id,
            String name,
            String currency,
            BigDecimal startingBalance,
            LocalDate startingDate,
            String strategyName,
            boolean active,
            BigDecimal currentBalance,
            BigDecimal dailyProfitTarget,
            BigDecimal dailyMaxLoss,
            BigDecimal weeklyProfitTarget,
            BigDecimal monthlyProfitTarget,
            BigDecimal annualProfitTarget,
            int tradingDaysPerWeek,
            String growthMethod,
            BigDecimal dailyGrowthPercent,
            BigDecimal ultimateTarget,
            BigDecimal reinvestPercent,
            BigDecimal savingsPercent,
            BigDecimal withdrawalPercent
    ) {
    }

    public record JournalRequest(
            @NotNull UUID accountId,
            @NotNull LocalDate date,
            @DecimalMin("0.00") BigDecimal profit,
            @DecimalMin("0.00") BigDecimal loss,
            @DecimalMin("0.00") BigDecimal fees,
            @DecimalMin("0.00") BigDecimal deposits,
            @DecimalMin("0.00") BigDecimal withdrawals,
            BigDecimal adjustments,
            String notes
    ) {
    }

    public record JournalView(
            UUID id,
            LocalDate date,
            BigDecimal openingBalance,
            BigDecimal profit,
            BigDecimal loss,
            BigDecimal fees,
            BigDecimal deposits,
            BigDecimal withdrawals,
            BigDecimal adjustments,
            BigDecimal netResult,
            BigDecimal closingBalance,
            BigDecimal dailyTarget,
            String targetStatus,
            boolean lossLimitReached,
            String notes
    ) {
    }

    public record ForexTxnRequest(
            @NotNull UUID accountId,
            @NotNull LocalDate date,
            @NotBlank String type,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            String notes
    ) {
    }

    public record ForexTxnView(UUID id, LocalDate date, String type, BigDecimal amount, String notes, String transferRef) {
    }

    public record TransferRequest(
            @NotNull UUID accountId,
            @NotNull @DecimalMin("0.01") BigDecimal amount,
            @NotNull LocalDate date,
            String notes
    ) {
    }

    public record MilestoneRequest(@NotBlank String name, @NotNull @DecimalMin("0.01") BigDecimal targetAmount) {
    }

    public record MilestoneView(
            UUID id,
            String name,
            BigDecimal targetAmount,
            boolean achieved,
            LocalDate achievedDate,
            BigDecimal progressPercent,
            BigDecimal remaining,
            boolean customMilestone
    ) {
    }

    public record AllocationRequestForex(
            @NotNull UUID accountId,
            @NotNull @DecimalMin("0.00") BigDecimal totalProfit,
            @NotNull LocalDate periodStart,
            @NotNull LocalDate periodEnd,
            String notes
    ) {
    }

    public record AllocationView(
            UUID id,
            BigDecimal totalProfit,
            BigDecimal reinvestedAmount,
            BigDecimal savingsAmount,
            BigDecimal withdrawalAmount,
            LocalDate periodStart,
            LocalDate periodEnd,
            boolean confirmed,
            String notes
    ) {
    }

    public record ForexSnapshot(
            UUID accountId,
            String accountName,
            String currency,
            boolean setupCompleted,
            BigDecimal startingBalance,
            BigDecimal currentBalance,
            BigDecimal dailyProfitLoss,
            BigDecimal monthlyProfitLoss,
            BigDecimal dailyTarget,
            BigDecimal dailyMaxLoss,
            BigDecimal dailyRemaining,
            BigDecimal targetPercent,
            BigDecimal lossUtilization,
            String tradingStatus,
            boolean lossLimitReached,
            BigDecimal ultimateTarget,
            BigDecimal remainingToUltimate,
            BigDecimal progressPercent,
            BigDecimal totalNetProfit,
            BigDecimal totalDeposits,
            BigDecimal totalWithdrawals,
            BigDecimal growthRatePercent,
            LocalDate estimatedTargetDate,
            int winDays,
            int lossDays,
            int flatDays
    ) {
    }

    public record ForexOverview(
            ForexSnapshot snapshot,
            List<ForexAccountView> accounts,
            List<JournalView> journal,
            List<DatePoint> actualGrowth,
            List<DatePoint> projectedGrowth,
            List<NamedAmount> profitVsLoss,
            List<MonthPoint> monthlyPerformance,
            List<MilestoneView> milestones,
            String disclaimer
    ) {
    }

    public record ProjectionRequest(
            UUID accountId,
            @NotNull @DecimalMin("0.00") BigDecimal startingBalance,
            BigDecimal dailyPercent,
            BigDecimal fixedDailyProfit,
            @Min(1) @Max(7) Integer tradingDaysPerWeek,
            @Min(0) Integer expectedLosingDaysPerMonth,
            @DecimalMin("0.00") BigDecimal averageLosingAmount,
            @DecimalMin("0.00") BigDecimal monthlyDeposits,
            @DecimalMin("0.00") BigDecimal monthlyWithdrawals,
            boolean compounding,
            LocalDate startDate,
            BigDecimal ultimateTarget,
            String scenarioType,
            boolean save,
            String name
    ) {
    }

    public record ProjectionResult(
            String disclaimer,
            String method,
            String assumptions,
            BigDecimal startingBalance,
            BigDecimal dailyExpectedProfit,
            BigDecimal weeklyExpectedProfit,
            BigDecimal monthlyExpectedProfit,
            BigDecimal annualExpectedProfit,
            BigDecimal projectedClosingBalance,
            LocalDate estimatedMillionDate,
            BigDecimal balanceAfter7Days,
            BigDecimal balanceAfter30Days,
            BigDecimal balanceAfter90Days,
            BigDecimal balanceAfter6Months,
            BigDecimal balanceAfter1Year,
            List<DatePoint> series
    ) {
    }

    public record SavedScenario(
            UUID id,
            String name,
            String scenarioType,
            BigDecimal startingBalance,
            BigDecimal dailyPercent,
            BigDecimal fixedDailyProfit,
            int tradingDaysPerWeek,
            int expectedLosingDaysPerMonth,
            BigDecimal averageLosingAmount,
            BigDecimal monthlyDeposits,
            BigDecimal monthlyWithdrawals,
            boolean compounding,
            String notes
    ) {
    }

    public record AlertItem(String severity, String title, String message) {
    }

    public record UpcomingItem(UUID id, LocalDate date, String kind, String description, BigDecimal amount, String status, String currency) {
    }

    public record RecentItem(UUID id, String kind, LocalDate date, String section, String description, BigDecimal amount, String status, String currency) {
    }

    public record DashboardView(
            MonthlySummary personal,
            ForexSnapshot forex,
            List<MonthPoint> cashFlow,
            List<NamedAmount> expenseBreakdown,
            List<DatePoint> forexGrowth,
            List<RecentItem> recentPersonal,
            List<RecentItem> recentForex,
            List<UpcomingItem> upcomingIncome,
            List<UpcomingItem> upcomingExpenses,
            List<AlertItem> alerts,
            List<GoalView> savings,
            List<MilestoneView> milestones
    ) {
    }

    public record NotificationView(UUID id, String title, String body, String type, boolean read, LocalDate noticeDate, String createdAt) {
    }

    public record ReportTable(
            String title,
            String currency,
            List<String> columns,
            List<List<String>> rows,
            List<String> totals,
            List<String> rowIds,
            List<String> rowKinds
    ) {
        public ReportTable(String title, String currency, List<String> columns, List<List<String>> rows, List<String> totals) {
            this(title, currency, columns, rows, totals, List.of(), List.of());
        }
    }
}
