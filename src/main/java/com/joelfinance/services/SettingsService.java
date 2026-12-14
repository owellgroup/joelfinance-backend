package com.joelfinance.services;

import com.joelfinance.dto.Contracts.PasswordChange;
import com.joelfinance.dto.Contracts.SettingsUpdate;
import com.joelfinance.dto.Contracts.SettingsView;
import com.joelfinance.entities.ApplicationSetting;
import com.joelfinance.entities.FinanceProfile;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.ApplicationSettingRepository;
import com.joelfinance.repositories.FinanceProfileRepository;
import com.joelfinance.repositories.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingsService {
    private final ApplicationSettingRepository settingRepository;
    private final FinanceProfileRepository profileRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public SettingsService(
            ApplicationSettingRepository settingRepository,
            FinanceProfileRepository profileRepository,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuditService auditService
    ) {
        this.settingRepository = settingRepository;
        this.profileRepository = profileRepository;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public SettingsView get(UserEntity user) {
        FinanceProfile profile = profileRepository.findByUser_Id(user.getId()).orElse(null);
        return new SettingsView(
                value(user, "theme", "SYSTEM"),
                profile == null ? value(user, "currency", "NAD") : profile.getCurrency(),
                value(user, "displayName", user.getFullName()),
                profile != null && profile.isAutoConfirmIncome(),
                Boolean.parseBoolean(value(user, "compactTables", "false"))
        );
    }

    @Transactional
    public SettingsView update(UserEntity user, SettingsUpdate request) {
        if (request.theme() != null) {
            put(user, "theme", request.theme());
        }
        if (request.displayName() != null && !request.displayName().isBlank()) {
            put(user, "displayName", request.displayName().trim());
            user.setFullName(request.displayName().trim());
            userRepository.save(user);
        }
        if (request.compactTables() != null) {
            put(user, "compactTables", Boolean.toString(request.compactTables()));
        }
        FinanceProfile profile = profileRepository.findByUser_Id(user.getId()).orElse(null);
        if (request.currency() != null && request.currency().length() == 3) {
            put(user, "currency", request.currency().toUpperCase());
            if (profile != null) {
                profile.setCurrency(request.currency().toUpperCase());
            }
        }
        if (request.autoConfirmIncome() != null && profile != null) {
            profile.setAutoConfirmIncome(request.autoConfirmIncome());
        }
        auditService.log(user, "UPDATE", "SETTINGS", user.getId(), "settings");
        return get(user);
    }

    @Transactional
    public void changePassword(UserEntity user, PasswordChange request) {
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        auditService.log(user, "PASSWORD", "USER", user.getId(), "password changed");
    }

    public String value(UserEntity user, String key, String fallback) {
        return settingRepository.findByUser_IdAndSettingKey(user.getId(), key).map(ApplicationSetting::getSettingValue).orElse(fallback);
    }

    public void put(UserEntity user, String key, String value) {
        ApplicationSetting setting = settingRepository.findByUser_IdAndSettingKey(user.getId(), key).orElseGet(ApplicationSetting::new);
        setting.setUser(user);
        setting.setSettingKey(key);
        setting.setSettingValue(value);
        settingRepository.save(setting);
    }
}
