package com.joelfinance.services;

import com.joelfinance.dto.AdminContracts.AdminCreateRequest;
import com.joelfinance.dto.AdminContracts.AdminPasswordRequest;
import com.joelfinance.dto.AdminContracts.AdminUpdateRequest;
import com.joelfinance.dto.AdminContracts.AdminView;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AdminService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ExpenseService expenseService;
    private final SettingsService settingsService;
    private final AuditService auditService;

    @PersistenceContext
    private EntityManager entityManager;

    public AdminService(UserRepository userRepository, PasswordEncoder passwordEncoder, ExpenseService expenseService, SettingsService settingsService, AuditService auditService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.expenseService = expenseService;
        this.settingsService = settingsService;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<AdminView> list(UserEntity actor) {
        return userRepository.findAllByOrderByEmailAsc().stream().map(user -> view(user, actor)).toList();
    }

    @Transactional
    public AdminView create(UserEntity actor, AdminCreateRequest request) {
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with that email already exists");
        }
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setFullName(request.fullName().trim());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setRole("ADMIN");
        user.setEnabled(true);
        user = userRepository.save(user);
        expenseService.seedDefaults(user);
        settingsService.put(user, "theme", "SYSTEM");
        settingsService.put(user, "displayName", user.getFullName());
        settingsService.put(user, "compactTables", "false");
        auditService.log(actor, "CREATE", "USER", user.getId(), user.getEmail());
        return view(user, actor);
    }

    @Transactional
    public AdminView update(UserEntity actor, UUID id, AdminUpdateRequest request) {
        UserEntity user = userRepository.findById(id).orElseThrow(() -> ApiException.notFound("Admin not found"));
        if (user.getId().equals(actor.getId()) && !Boolean.TRUE.equals(request.enabled())) {
            throw ApiException.badRequest("You cannot disable your own account");
        }
        if (user.isEnabled() && !Boolean.TRUE.equals(request.enabled()) && userRepository.countByEnabledTrue() <= 1) {
            throw ApiException.badRequest("Keep at least one active admin");
        }
        user.setFullName(request.fullName().trim());
        user.setEnabled(Boolean.TRUE.equals(request.enabled()));
        settingsService.put(user, "displayName", user.getFullName());
        auditService.log(actor, "UPDATE", "USER", user.getId(), user.getEmail());
        return view(user, actor);
    }

    @Transactional
    public void resetPassword(UserEntity actor, UUID id, AdminPasswordRequest request) {
        UserEntity user = userRepository.findById(id).orElseThrow(() -> ApiException.notFound("Admin not found"));
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        auditService.log(actor, "PASSWORD", "USER", user.getId(), "password reset");
    }

    @Transactional
    public void delete(UserEntity actor, UUID id) {
        UserEntity user = userRepository.findById(id).orElseThrow(() -> ApiException.notFound("Admin not found"));
        if (user.getId().equals(actor.getId())) {
            throw ApiException.badRequest("You cannot remove your own account");
        }
        if (user.isEnabled() && userRepository.countByEnabledTrue() <= 1) {
            throw ApiException.badRequest("Keep at least one active admin");
        }
        if (hasBusinessData(id)) {
            throw ApiException.conflict("This admin has finance records. Disable the account instead of deleting it.");
        }
        for (String table : List.of(
                "auth_sessions", "application_settings", "notifications", "project_notifications",
                "project_categories", "project_tags", "expense_categories"
        )) {
            entityManager.createNativeQuery("DELETE FROM joelfinance." + table + " WHERE user_id = :id")
                    .setParameter("id", id)
                    .executeUpdate();
        }
        entityManager.createNativeQuery("UPDATE joelfinance.audit_logs SET user_id = NULL WHERE user_id = :id")
                .setParameter("id", id)
                .executeUpdate();
        try {
            userRepository.delete(user);
            userRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("This admin has finance records. Disable the account instead of deleting it.");
        }
        auditService.log(actor, "DELETE", "USER", id, user.getEmail());
    }

    private boolean hasBusinessData(UUID id) {
        Number count = (Number) entityManager.createNativeQuery("""
                SELECT (
                    (SELECT COUNT(*) FROM joelfinance.finance_profiles WHERE user_id = :id) +
                    (SELECT COUNT(*) FROM joelfinance.income_sources WHERE user_id = :id) +
                    (SELECT COUNT(*) FROM joelfinance.expenses WHERE user_id = :id) +
                    (SELECT COUNT(*) FROM joelfinance.pocket_money_allocations WHERE user_id = :id) +
                    (SELECT COUNT(*) FROM joelfinance.savings_goals WHERE user_id = :id) +
                    (SELECT COUNT(*) FROM joelfinance.monthly_budgets WHERE user_id = :id) +
                    (SELECT COUNT(*) FROM joelfinance.forex_accounts WHERE user_id = :id) +
                    (SELECT COUNT(*) FROM joelfinance.projects WHERE user_id = :id) +
                    (SELECT COUNT(*) FROM joelfinance.tasks WHERE user_id = :id)
                )
                """).setParameter("id", id).getSingleResult();
        return count.longValue() > 0;
    }

    private AdminView view(UserEntity user, UserEntity actor) {
        return new AdminView(user.getId(), user.getEmail(), user.getFullName(), user.isEnabled(), user.getId().equals(actor.getId()));
    }
}
