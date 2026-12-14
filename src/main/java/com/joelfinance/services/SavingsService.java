package com.joelfinance.services;

import com.joelfinance.dto.Contracts.ContributionRequest;
import com.joelfinance.dto.Contracts.ContributionView;
import com.joelfinance.dto.Contracts.GoalRequest;
import com.joelfinance.dto.Contracts.GoalView;
import com.joelfinance.entities.SavingsContribution;
import com.joelfinance.entities.SavingsGoal;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.enums.GoalStatus;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.SavingsContributionRepository;
import com.joelfinance.repositories.SavingsGoalRepository;
import com.joelfinance.utilities.Money;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class SavingsService {
    private final SavingsGoalRepository goalRepository;
    private final SavingsContributionRepository contributionRepository;
    private final AuditService auditService;

    public SavingsService(SavingsGoalRepository goalRepository, SavingsContributionRepository contributionRepository, AuditService auditService) {
        this.goalRepository = goalRepository;
        this.contributionRepository = contributionRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<GoalView> list(UserEntity user) {
        return goalRepository.findByUser_IdOrderByNameAsc(user.getId()).stream().map(this::toView).toList();
    }

    @Transactional
    public GoalView create(UserEntity user, GoalRequest request) {
        SavingsGoal goal = new SavingsGoal();
        apply(goal, user, request);
        goal = goalRepository.save(goal);
        auditService.log(user, "CREATE", "SAVINGS_GOAL", goal.getId(), goal.getName());
        return toView(goal);
    }

    @Transactional
    public GoalView update(UserEntity user, UUID id, GoalRequest request) {
        SavingsGoal goal = owned(user, id);
        apply(goal, user, request);
        auditService.log(user, "UPDATE", "SAVINGS_GOAL", goal.getId(), goal.getName());
        return toView(goal);
    }

    @Transactional
    public void delete(UserEntity user, UUID id) {
        SavingsGoal goal = owned(user, id);
        contributionRepository.findByGoal_IdOrderByContributionDateAsc(goal.getId()).forEach(contributionRepository::delete);
        goalRepository.delete(goal);
        auditService.log(user, "DELETE", "SAVINGS_GOAL", id, goal.getName());
    }

    @Transactional
    public GoalView contribute(UserEntity user, ContributionRequest request) {
        SavingsGoal goal = owned(user, request.goalId());
        SavingsContribution contribution = new SavingsContribution();
        contribution.setGoal(goal);
        contribution.setUser(user);
        contribution.setAmount(Money.scale(request.amount()));
        contribution.setContributionDate(request.date());
        contribution.setConfirmed(request.confirmed());
        contribution.setNotes(request.notes());
        if (request.confirmed()) {
            contribution.setConfirmedAt(Instant.now());
        }
        contributionRepository.save(contribution);
        refreshStatus(goal);
        auditService.log(user, "CREATE", "SAVINGS_CONTRIBUTION", contribution.getId(), goal.getName());
        return toView(goal);
    }

    @Transactional
    public GoalView confirm(UserEntity user, UUID contributionId) {
        SavingsContribution contribution = contributionRepository.findById(contributionId)
                .filter(item -> item.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> ApiException.notFound("Contribution not found"));
        contribution.setConfirmed(true);
        contribution.setConfirmedAt(Instant.now());
        refreshStatus(contribution.getGoal());
        auditService.log(user, "CONFIRM", "SAVINGS_CONTRIBUTION", contribution.getId(), contribution.getGoal().getName());
        return toView(contribution.getGoal());
    }

    @Transactional
    public void deleteContribution(UserEntity user, UUID contributionId) {
        SavingsContribution contribution = contributionRepository.findById(contributionId)
                .filter(item -> item.getUser().getId().equals(user.getId()))
                .orElseThrow(() -> ApiException.notFound("Contribution not found"));
        SavingsGoal goal = contribution.getGoal();
        contributionRepository.delete(contribution);
        refreshStatus(goal);
    }

    private void apply(SavingsGoal goal, UserEntity user, GoalRequest request) {
        goal.setUser(user);
        goal.setName(request.name().trim());
        goal.setAccountName(request.accountName());
        goal.setTargetAmount(Money.scale(request.targetAmount()));
        goal.setMonthlyTarget(Money.scale(request.monthlyTarget() == null ? BigDecimal.ZERO : request.monthlyTarget()));
        goal.setTargetDate(request.targetDate());
        goal.setCurrency(request.currency() == null ? "NAD" : request.currency().toUpperCase());
        goal.setNotes(request.notes());
        if (goal.getStatus() == null) {
            goal.setStatus(GoalStatus.ACTIVE);
        }
    }

    private void refreshStatus(SavingsGoal goal) {
        BigDecimal confirmed = Money.nz(contributionRepository.sumConfirmed(goal.getId()));
        if (goal.getTargetAmount().compareTo(BigDecimal.ZERO) > 0 && confirmed.compareTo(goal.getTargetAmount()) >= 0) {
            goal.setStatus(GoalStatus.COMPLETED);
        } else if (goal.getStatus() == GoalStatus.COMPLETED) {
            goal.setStatus(GoalStatus.ACTIVE);
        }
    }

    private SavingsGoal owned(UserEntity user, UUID id) {
        return goalRepository.findByIdAndUser_Id(id, user.getId()).orElseThrow(() -> ApiException.notFound("Savings goal not found"));
    }

    private GoalView toView(SavingsGoal goal) {
        List<SavingsContribution> contributions = goal.getId() == null
                ? List.of()
                : contributionRepository.findByGoal_IdOrderByContributionDateAsc(goal.getId());
        BigDecimal confirmed = contributions.stream().filter(SavingsContribution::isConfirmed).map(SavingsContribution::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal pending = contributions.stream().filter(item -> !item.isConfirmed()).map(SavingsContribution::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new GoalView(
                goal.getId(),
                goal.getName(),
                goal.getAccountName(),
                goal.getTargetAmount(),
                goal.getMonthlyTarget(),
                Money.scale(confirmed),
                Money.scale(pending),
                FinanceCalculationService.percent(confirmed, goal.getTargetAmount()),
                goal.getTargetDate(),
                goal.getCurrency(),
                goal.getStatus().name(),
                goal.getNotes(),
                contributions.stream().map(item -> new ContributionView(item.getId(), goal.getId(), item.getContributionDate(), item.getAmount(), item.isConfirmed(), item.getNotes())).toList()
        );
    }
}
