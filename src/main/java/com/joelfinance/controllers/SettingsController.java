package com.joelfinance.controllers;

import com.joelfinance.dto.ApiResponse;
import com.joelfinance.dto.Contracts.NotificationView;
import com.joelfinance.dto.Contracts.PasswordChange;
import com.joelfinance.dto.Contracts.SettingsUpdate;
import com.joelfinance.dto.Contracts.SettingsView;
import com.joelfinance.security.CurrentUser;
import com.joelfinance.services.NotificationService;
import com.joelfinance.services.SettingsService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
public class SettingsController {
    private final SettingsService settingsService;
    private final NotificationService notificationService;
    private final CurrentUser currentUser;

    public SettingsController(SettingsService settingsService, NotificationService notificationService, CurrentUser currentUser) {
        this.settingsService = settingsService;
        this.notificationService = notificationService;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/settings")
    public ApiResponse<SettingsView> get() {
        return ApiResponse.ok(settingsService.get(currentUser.require()));
    }

    @PutMapping("/api/settings")
    public ApiResponse<SettingsView> update(@RequestBody SettingsUpdate request) {
        return ApiResponse.ok("Settings saved", settingsService.update(currentUser.require(), request));
    }

    @PutMapping("/api/settings/password")
    public ApiResponse<Void> password(@Valid @RequestBody PasswordChange request) {
        settingsService.changePassword(currentUser.require(), request);
        return ApiResponse.ok("Password updated", null);
    }

    @GetMapping("/api/notifications")
    public ApiResponse<Map<String, Object>> notifications() {
        var user = currentUser.require();
        List<NotificationView> items = notificationService.list(user);
        return ApiResponse.ok(Map.of("items", items, "unread", notificationService.unread(user)));
    }

    @PostMapping("/api/notifications/{id}/read")
    public ApiResponse<Void> read(@PathVariable UUID id) {
        notificationService.markRead(currentUser.require(), id);
        return ApiResponse.ok("Notification read", null);
    }

    @PostMapping("/api/notifications/read-all")
    public ApiResponse<Void> readAll() {
        notificationService.markAllRead(currentUser.require());
        return ApiResponse.ok("Notifications cleared", null);
    }

    @DeleteMapping("/api/notifications/{id}")
    public ApiResponse<Void> deleteNotification(@PathVariable UUID id) {
        notificationService.delete(currentUser.require(), id);
        return ApiResponse.ok("Notification deleted", null);
    }
}
