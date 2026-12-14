package com.joelfinance.config;

import com.joelfinance.entities.UserEntity;
import com.joelfinance.repositories.UserRepository;
import com.joelfinance.services.ExpenseService;
import com.joelfinance.services.RecurrenceService;
import com.joelfinance.services.SettingsService;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class DataSeeder implements ApplicationRunner {
    private final AppProperties properties;
    private final UserRepository userRepository;
    private final ExpenseService expenseService;
    private final PasswordEncoder passwordEncoder;
    private final SettingsService settingsService;
    private final RecurrenceService recurrenceService;

    public DataSeeder(
            AppProperties properties,
            UserRepository userRepository,
            ExpenseService expenseService,
            PasswordEncoder passwordEncoder,
            SettingsService settingsService,
            RecurrenceService recurrenceService
    ) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.expenseService = expenseService;
        this.passwordEncoder = passwordEncoder;
        this.settingsService = settingsService;
        this.recurrenceService = recurrenceService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = properties.getAdmin().getEmail();
        UserEntity admin = userRepository.findByEmailIgnoreCase(email).orElseGet(() -> createAdmin(email));
        expenseService.seedDefaults(admin);
        if (settingsService.value(admin, "theme", null) == null) {
            settingsService.put(admin, "theme", "SYSTEM");
            settingsService.put(admin, "displayName", admin.getFullName());
            settingsService.put(admin, "compactTables", "false");
        }
        recurrenceService.recoverAll();
    }

    private UserEntity createAdmin(String email) {
        String password = properties.getAdmin().getInitialPassword();
        if (password == null || password.isBlank()) {
            throw new IllegalStateException("ADMIN_INITIAL_PASSWORD is required to create the administrator");
        }
        UserEntity user = new UserEntity();
        user.setEmail(email.trim().toLowerCase());
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setFullName("Joel");
        user.setRole("ADMIN");
        user.setEnabled(true);
        return userRepository.save(user);
    }
}
