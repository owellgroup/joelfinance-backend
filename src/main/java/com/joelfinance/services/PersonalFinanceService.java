package com.joelfinance.services;

import com.joelfinance.dto.Contracts.FinanceOverview;
import com.joelfinance.dto.Contracts.IncomeCreateRequest;
import com.joelfinance.dto.Contracts.ProfileView;
import com.joelfinance.dto.Contracts.SetupRequest;
import com.joelfinance.entities.FinanceProfile;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.enums.Frequency;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.FinanceProfileRepository;
import com.joelfinance.utilities.DateRanges;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;

@Service
public class PersonalFinanceService {
    private final FinanceProfileRepository profileRepository;
    private final IncomeService incomeService;
    private final SavingsService savingsService;
    private final FinanceCalculationService calculationService;
    private final AuditService auditService;

    public PersonalFinanceService(
            FinanceProfileRepository profileRepository,
            IncomeService incomeService,
            SavingsService savingsService,
            FinanceCalculationService calculationService,
            AuditService auditService
    ) {
        this.profileRepository = profileRepository;
        this.incomeService = incomeService;
        this.savingsService = savingsService;
        this.calculationService = calculationService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public ProfileView profile(UserEntity user) {
        return profileRepository.findByUser_Id(user.getId()).map(this::toView).orElse(
                new ProfileView("NAD", BigDecimal.ZERO, Frequency.MONTHLY.name(), null, null, true, BigDecimal.ZERO, BigDecimal.ZERO, false, false)
        );
    }

    @Transactional
    public ProfileView setup(UserEntity user, SetupRequest request) {
        FinanceProfile profile = profileRepository.findByUser_Id(user.getId()).orElseGet(FinanceProfile::new);
        if (profile.isSetupCompleted()) {
            throw ApiException.conflict("Personal finance is already set up. Edit income, pocket money or savings instead.");
        }
        profile.setUser(user);
        profile.setCurrency(request.currency().toUpperCase());
        profile.setMonthlyIncome(Money.scale(request.monthlyIncome()));
        profile.setFrequency(request.frequency());
        profile.setPaymentDay(request.paymentDate().getDayOfMonth());
        profile.setSecondPaymentDay(request.secondPaymentDay());
        profile.setFixed(request.fixed());
        profile.setPocketMoneyMonthly(Money.scale(request.pocketMoney()));
        profile.setMonthlySavings(Money.scale(request.monthlySavings()));
        profile.setAutoConfirmIncome(request.autoConfirm());
        profile.setSetupCompleted(true);
        profileRepository.save(profile);
        String name = request.incomeName() == null || request.incomeName().isBlank() ? "Salary" : request.incomeName().trim();
        incomeService.create(user, new IncomeCreateRequest(
                name,
                request.monthlyIncome(),
                request.currency(),
                request.frequency(),
                request.paymentDate().getDayOfMonth(),
                request.secondPaymentDay(),
                request.paymentDate().getDayOfWeek().getValue(),
                request.intervalDays(),
                request.paymentDate(),
                null,
                request.autoConfirm(),
                "Created from personal finance setup"
        ));
        if (request.monthlySavings().compareTo(BigDecimal.ZERO) > 0) {
            savingsService.create(user, new com.joelfinance.dto.Contracts.GoalRequest(
                    "Monthly savings",
                    "Savings",
                    request.monthlySavings().multiply(new BigDecimal("12")),
                    request.monthlySavings(),
                    null,
                    request.currency(),
                    "Planned monthly savings from setup. Confirm each transfer before it leaves actual cash."
            ));
        }
        auditService.log(user, "SETUP", "FINANCE_PROFILE", profile.getId(), name);
        return toView(profile);
    }

    @Transactional
    public FinanceOverview overview(UserEntity user, String preset, java.time.LocalDate from, java.time.LocalDate to) {
        return calculationService.overview(user, DateRanges.resolve(preset, from, to));
    }

    @Transactional
    public com.joelfinance.dto.Contracts.MonthlySummary monthly(UserEntity user, Integer year, Integer month) {
        YearMonth period = year == null || month == null ? YearMonth.now() : YearMonth.of(year, month);
        return calculationService.summarize(user, period);
    }

    private ProfileView toView(FinanceProfile profile) {
        return new ProfileView(
                profile.getCurrency(),
                profile.getMonthlyIncome(),
                profile.getFrequency().name(),
                profile.getPaymentDay(),
                profile.getSecondPaymentDay(),
                profile.isFixed(),
                profile.getPocketMoneyMonthly(),
                profile.getMonthlySavings(),
                profile.isSetupCompleted(),
                profile.isAutoConfirmIncome()
        );
    }
}
