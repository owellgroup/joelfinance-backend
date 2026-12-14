package com.joelfinance.controllers;

import com.joelfinance.dto.AdminContracts.AdminCreateRequest;
import com.joelfinance.dto.AdminContracts.AdminPasswordRequest;
import com.joelfinance.dto.AdminContracts.AdminUpdateRequest;
import com.joelfinance.dto.AdminContracts.AdminView;
import com.joelfinance.dto.ApiResponse;
import com.joelfinance.security.CurrentUser;
import com.joelfinance.services.AdminService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
public class AdminController {
    private final AdminService admins;
    private final CurrentUser currentUser;

    public AdminController(AdminService admins, CurrentUser currentUser) {
        this.admins = admins;
        this.currentUser = currentUser;
    }

    @GetMapping("/api/admins")
    public ApiResponse<List<AdminView>> list() {
        return ApiResponse.ok(admins.list(currentUser.require()));
    }

    @PostMapping("/api/admins")
    public ApiResponse<AdminView> create(@Valid @RequestBody AdminCreateRequest request) {
        return ApiResponse.ok("Admin added", admins.create(currentUser.require(), request));
    }

    @PutMapping("/api/admins/{id}")
    public ApiResponse<AdminView> update(@PathVariable UUID id, @Valid @RequestBody AdminUpdateRequest request) {
        return ApiResponse.ok("Admin updated", admins.update(currentUser.require(), id, request));
    }

    @PutMapping("/api/admins/{id}/password")
    public ApiResponse<Void> password(@PathVariable UUID id, @Valid @RequestBody AdminPasswordRequest request) {
        admins.resetPassword(currentUser.require(), id, request);
        return ApiResponse.ok("Password updated", null);
    }

    @DeleteMapping("/api/admins/{id}")
    public ApiResponse<Void> delete(@PathVariable UUID id) {
        admins.delete(currentUser.require(), id);
        return ApiResponse.ok("Admin removed", null);
    }
}
