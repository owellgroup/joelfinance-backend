package com.joelfinance.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public final class AdminContracts {
    private AdminContracts() {
    }

    public record AdminView(UUID id, String email, String fullName, boolean enabled, boolean self) {
    }

    public record AdminCreateRequest(
            @NotBlank @Email String email,
            @NotBlank @Size(max = 120) String fullName,
            @NotBlank @Size(min = 8, max = 100) String password
    ) {
    }

    public record AdminUpdateRequest(@NotBlank @Size(max = 120) String fullName, @NotNull Boolean enabled) {
    }

    public record AdminPasswordRequest(@NotBlank @Size(min = 8, max = 100) String password) {
    }
}
