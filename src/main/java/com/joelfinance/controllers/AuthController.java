package com.joelfinance.controllers;

import com.joelfinance.dto.ApiResponse;
import com.joelfinance.dto.Contracts.LoginRequest;
import com.joelfinance.dto.Contracts.LoginResponse;
import com.joelfinance.dto.Contracts.UserView;
import com.joelfinance.security.AuthCookies;
import com.joelfinance.security.CurrentUser;
import com.joelfinance.services.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final CurrentUser currentUser;
    private final AuthCookies cookies;

    public AuthController(AuthService authService, CurrentUser currentUser, AuthCookies cookies) {
        this.authService = authService;
        this.currentUser = currentUser;
        this.cookies = cookies;
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http, HttpServletResponse response) {
        cookies.requireClient(http);
        AuthService.Issued issued = authService.login(request);
        cookies.write(response, issued.refreshToken());
        return ApiResponse.ok(issued.response());
    }

    @PostMapping("/refresh")
    public ApiResponse<LoginResponse> refresh(HttpServletRequest request, HttpServletResponse response) {
        cookies.requireClient(request);
        AuthService.Issued issued = authService.refresh(cookies.read(request));
        cookies.write(response, issued.refreshToken());
        return ApiResponse.ok(issued.response());
    }

    @PostMapping("/session")
    public ApiResponse<Void> session(HttpServletRequest request, HttpServletResponse response) {
        cookies.requireClient(request);
        cookies.write(response, authService.issueFor(currentUser.require()));
        return ApiResponse.ok("Session kept", null);
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            HttpServletRequest request,
            HttpServletResponse response,
            @RequestHeader(value = "Authorization", required = false) String authorization
    ) {
        cookies.requireClient(request);
        authService.logout(authorization, cookies.read(request));
        cookies.clear(response);
        return ApiResponse.ok("Signed out", null);
    }

    @GetMapping("/me")
    public ApiResponse<UserView> me() {
        return ApiResponse.ok(authService.me(currentUser.require()));
    }
}
