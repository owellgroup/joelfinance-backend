package com.joelfinance.services;

import com.joelfinance.dto.Contracts.DatePoint;
import com.joelfinance.dto.Contracts.ProjectionRequest;
import com.joelfinance.dto.Contracts.ProjectionResult;
import com.joelfinance.dto.Contracts.SavedScenario;
import com.joelfinance.entities.ForexAccount;
import com.joelfinance.entities.ForexProjectionScenario;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.ForexAccountRepository;
import com.joelfinance.repositories.ForexDailyJournalRepository;
import com.joelfinance.repositories.ForexProjectionScenarioRepository;
import com.joelfinance.repositories.ForexSettingsRepository;
import com.joelfinance.utilities.Money;
import com.joelfinance.utilities.RecurrenceUtil;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class ForexProjectionService {
    public static final String DISCLAIMER = "This is a mathematical projection, not a promise of profit. Forex results are uncertain and losing days are part of the scenario you choose.";

    private final ForexProjectionScenarioRepository scenarioRepository;
    private final ForexAccountRepository accountRepository;
    private final ForexSettingsRepository settingsRepository;
    private final ForexDailyJournalRepository journalRepository;

    public ForexProjectionService(
            ForexProjectionScenarioRepository scenarioRepository,
            ForexAccountRepository accountRepository,
            ForexSettingsRepository settingsRepository,
            ForexDailyJournalRepository journalRepository
    ) {
        this.scenarioRepository = scenarioRepository;
        this.accountRepository = accountRepository;
        this.settingsRepository = settingsRepository;
        this.journalRepository = journalRepository;
    }

    @Transactional
    public ProjectionResult calculate(UserEntity user, ProjectionRequest request) {
        ProjectionResult result = simulate(request);
        if (request.save()) {
            if (request.accountId() == null) {
                throw ApiException.badRequest("Choose a forex account before saving a scenario");
            }
            ForexAccount account = accountRepository.findByIdAndUser_Id(request.accountId(), user.getId())
                    .orElseThrow(() -> ApiException.notFound("Forex account not found"));
            ForexProjectionScenario scenario = new ForexProjectionScenario();
            scenario.setAccount(account);
            scenario.setName(request.name() == null || request.name().isBlank() ? "Custom scenario" : request.name().trim());
            scenario.setScenarioType(request.scenarioType() == null ? "CUSTOM" : request.scenarioType());
            scenario.setStartingBalance(result.startingBalance());
            scenario.setDailyPercent(nz(request.dailyPercent()));
            scenario.setFixedDailyProfit(nz(request.fixedDailyProfit()));
            scenario.setTradingDaysPerWeek(days(request.tradingDaysPerWeek()));
            scenario.setExpectedLosingDaysPerMonth(request.expectedLosingDaysPerMonth() == null ? 0 : request.expectedLosingDaysPerMonth());
            scenario.setAverageLosingAmount(nz(request.averageLosingAmount()));
            scenario.setMonthlyDeposits(nz(request.monthlyDeposits()));
            scenario.setMonthlyWithdrawals(nz(request.monthlyWithdrawals()));
            scenario.setCompounding(request.compounding());
            scenario.setNotes(result.assumptions());
            scenarioRepository.save(scenario);
        }
        return result;
    }

    public ProjectionResult simulate(ProjectionRequest request) {
        BigDecimal start = Money.scale(request.startingBalance());
        boolean compound = request.compounding();
        BigDecimal percent = nz(request.dailyPercent());
        BigDecimal fixed = Money.scale(nz(request.fixedDailyProfit()));
        int tradingDays = days(request.tradingDaysPerWeek());
        int losingDays = request.expectedLosingDaysPerMonth() == null ? 0 : Math.max(0, request.expectedLosingDaysPerMonth());
        BigDecimal averageLoss = Money.scale(nz(request.averageLosingAmount()));
        BigDecimal deposits = Money.scale(nz(request.monthlyDeposits()));
        BigDecimal withdrawals = Money.scale(nz(request.monthlyWithdrawals()));
        LocalDate startDate = request.startDate() == null ? LocalDate.now() : request.startDate();
        BigDecimal ultimate = request.ultimateTarget() == null ? new BigDecimal("1000000.00") : Money.scale(request.ultimateTarget());

        BigDecimal balance = start;
        LocalDate millionDate = null;
        BigDecimal after7 = start;
        BigDecimal after30 = start;
        BigDecimal after90 = start;
        BigDecimal after182 = start;
        BigDecimal after365 = start;
        List<DatePoint> series = new ArrayList<>();
        series.add(new DatePoint(startDate, start, BigDecimal.ZERO));
        YearMonth cachedMonth = null;
        Set<LocalDate> lossDates = Set.of();
        int maxDays = 365 * 40;
        for (int day = 1; day <= maxDays; day++) {
            LocalDate date = startDate.plusDays(day);
            YearMonth month = YearMonth.from(date);
            if (!month.equals(cachedMonth)) {
                cachedMonth = month;
                lossDates = lossDates(month, tradingDays, losingDays, startDate);
            }
            if (date.getDayOfMonth() == 1) {
                balance = balance.add(deposits).subtract(withdrawals);
            }
            if (RecurrenceUtil.isTradingDay(date, tradingDays)) {
                if (lossDates.contains(date)) {
                    balance = balance.subtract(averageLoss);
                } else if (compound) {
                    balance = balance.add(balance.multiply(percent).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP));
                } else {
                    balance = balance.add(fixed);
                }
            }
            if (balance.compareTo(BigDecimal.ZERO) < 0) {
                balance = BigDecimal.ZERO;
            }
            balance = Money.scale(balance);
            if (millionDate == null && balance.compareTo(ultimate) >= 0) {
                millionDate = date;
            }
            if (day == 7) after7 = balance;
            if (day == 30) after30 = balance;
            if (day == 90) after90 = balance;
            if (day == 182) after182 = balance;
            if (day == 365) after365 = balance;
            if (day % 14 == 0 && series.size() < 180) {
                series.add(new DatePoint(date, balance, balance.subtract(start)));
            }
            if (day >= 365 && millionDate != null) {
                series.add(new DatePoint(date, balance, balance.subtract(start)));
                break;
            }
        }
        BigDecimal dailyExpected = compound
                ? start.multiply(percent).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP)
                : fixed;
        BigDecimal weekly = compound ? after7.subtract(start) : fixed.multiply(BigDecimal.valueOf(tradingDays));
        BigDecimal monthly = compound
                ? after30.subtract(start)
                : weekly.multiply(new BigDecimal("52")).divide(new BigDecimal("12"), 2, RoundingMode.HALF_UP);
        BigDecimal annual = compound ? after365.subtract(start) : weekly.multiply(new BigDecimal("52"));
        String assumptions = "Starting balance " + start.toPlainString()
                + ", " + (compound ? percent.toPlainString() + "% compound daily growth" : "fixed daily profit " + fixed.toPlainString())
                + ", " + tradingDays + " trading days each week (Monday through day " + tradingDays + ")"
                + ", " + losingDays + " assumed losing days per month at " + averageLoss.toPlainString()
                + ", monthly deposits " + deposits.toPlainString()
                + ", monthly withdrawals " + withdrawals.toPlainString()
                + ". Weekly and annual target figures for fixed profit ignore losing days. The balance checkpoints include them.";
        return new ProjectionResult(
                DISCLAIMER,
                compound ? "COMPOUND" : "FIXED",
                assumptions,
                start,
                Money.scale(dailyExpected),
                Money.scale(weekly),
                Money.scale(monthly),
                Money.scale(annual),
                after365,
                millionDate,
                after7,
                after30,
                after90,
                after182,
                after365,
                series
        );
    }

    @Transactional(readOnly = true)
    public List<ProjectionRequest> presets(UserEntity user, UUID accountId) {
        ForexAccount account = accountRepository.findByIdAndUser_Id(accountId, user.getId())
                .orElseThrow(() -> ApiException.notFound("Forex account not found"));
        var journals = journalRepository.findByAccount_IdOrderByJournalDateAsc(account.getId());
        BigDecimal start = journals.isEmpty() ? account.getStartingBalance() : journals.get(journals.size() - 1).getClosingBalance();
        BigDecimal daily = settingsRepository.findByAccount_Id(account.getId())
                .map(item -> item.getDailyProfitTarget())
                .filter(amount -> amount.compareTo(BigDecimal.ZERO) > 0)
                .orElse(new BigDecimal("500.00"));
        return List.of(
                preset(accountId, start, "CONSERVATIVE", false, new BigDecimal("0.30"), daily.multiply(new BigDecimal("0.4")), 4, 8, daily.multiply(new BigDecimal("0.4"))),
                preset(accountId, start, "MODERATE", false, new BigDecimal("1.00"), daily, 5, 4, daily.multiply(new BigDecimal("0.6"))),
                preset(accountId, start, "AGGRESSIVE", true, new BigDecimal("2.00"), daily.multiply(new BigDecimal("1.5")), 5, 2, daily.multiply(new BigDecimal("0.5")))
        );
    }

    @Transactional(readOnly = true)
    public List<SavedScenario> saved(UserEntity user, UUID accountId) {
        accountRepository.findByIdAndUser_Id(accountId, user.getId())
                .orElseThrow(() -> ApiException.notFound("Forex account not found"));
        return scenarioRepository.findByAccount_IdOrderByCreatedAtDesc(accountId).stream().map(item -> new SavedScenario(
                item.getId(), item.getName(), item.getScenarioType(), item.getStartingBalance(), item.getDailyPercent(),
                item.getFixedDailyProfit(), item.getTradingDaysPerWeek(), item.getExpectedLosingDaysPerMonth(),
                item.getAverageLosingAmount(), item.getMonthlyDeposits(), item.getMonthlyWithdrawals(), item.isCompounding(), item.getNotes()
        )).toList();
    }

    @Transactional
    public void delete(UserEntity user, UUID id) {
        ForexProjectionScenario scenario = scenarioRepository.findByIdAndAccount_User_Id(id, user.getId())
                .orElseThrow(() -> ApiException.notFound("Scenario not found"));
        scenarioRepository.delete(scenario);
    }

    private ProjectionRequest preset(UUID accountId, BigDecimal start, String type, boolean compound, BigDecimal percent,
                                     BigDecimal fixed, int days, int losing, BigDecimal loss) {
        return new ProjectionRequest(accountId, Money.scale(start), percent, Money.scale(fixed), days, losing, Money.scale(loss),
                BigDecimal.ZERO, BigDecimal.ZERO, compound, LocalDate.now(), new BigDecimal("1000000.00"), type, false, type);
    }

    private Set<LocalDate> lossDates(YearMonth month, int tradingDays, int losingDays, LocalDate startDate) {
        List<LocalDate> trading = new ArrayList<>();
        for (int day = 1; day <= month.lengthOfMonth(); day++) {
            LocalDate date = month.atDay(day);
            if (date.isAfter(startDate) && RecurrenceUtil.isTradingDay(date, tradingDays)) {
                trading.add(date);
            }
        }
        Set<LocalDate> chosen = new HashSet<>();
        if (losingDays <= 0 || trading.isEmpty()) {
            return chosen;
        }
        int count = Math.min(losingDays, trading.size());
        double step = (double) trading.size() / count;
        for (int i = 0; i < count; i++) {
            int index = (int) Math.floor((i + 1) * step) - 1;
            if (index < 0) {
                index = 0;
            }
            if (index >= trading.size()) {
                index = trading.size() - 1;
            }
            chosen.add(trading.get(index));
        }
        return chosen;
    }

    private int days(Integer value) {
        if (value == null) {
            return 5;
        }
        return Math.max(1, Math.min(7, value));
    }

    private BigDecimal nz(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
