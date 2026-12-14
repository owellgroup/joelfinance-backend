package com.joelfinance.services;

import com.joelfinance.config.AppProperties;
import com.joelfinance.dto.Contracts.LoginRequest;
import com.joelfinance.dto.Contracts.LoginResponse;
import com.joelfinance.dto.Contracts.UserView;
import com.joelfinance.entities.AuthSession;
import com.joelfinance.entities.RevokedToken;
import com.joelfinance.entities.UserEntity;
import com.joelfinance.exceptions.ApiException;
import com.joelfinance.repositories.AuthSessionRepository;
import com.joelfinance.repositories.RevokedTokenRepository;
import com.joelfinance.repositories.UserRepository;
import com.joelfinance.security.JwtService;
import io.jsonwebtoken.Claims;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;

@Service
public class AuthService {
    public record Issued(LoginResponse response, String refreshToken) {
    }

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final RevokedTokenRepository revokedTokenRepository;
    private final AuthSessionRepository sessionRepository;
    private final SettingsService settingsService;
    private final AppProperties properties;
    private final SecureRandom random = new SecureRandom();

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            RevokedTokenRepository revokedTokenRepository,
            AuthSessionRepository sessionRepository,
            SettingsService settingsService,
            AppProperties properties
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.revokedTokenRepository = revokedTokenRepository;
        this.sessionRepository = sessionRepository;
        this.settingsService = settingsService;
        this.properties = properties;
    }

    @Transactional
    public Issued login(LoginRequest request) {
        UserEntity user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        if (!user.isEnabled() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid email or password");
        }
        return issue(user);
    }

    @Transactional
    public String issueFor(UserEntity user) {
        return issue(user).refreshToken();
    }

    @Transactional
    public Issued refresh(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw ApiException.unauthorized("Sign in to continue");
        }
        AuthSession session = sessionRepository.findByTokenHash(hash(rawToken))
                .orElseThrow(() -> ApiException.unauthorized("Sign in to continue"));
        Instant now = Instant.now();
        if (session.getRevokedAt() != null || session.getExpiresAt().isBefore(now) || !session.getUser().isEnabled()) {
            throw ApiException.unauthorized("Sign in to continue");
        }
        session.setRevokedAt(now);
        session.setLastUsedAt(now);
        return issue(session.getUser());
    }

    @Transactional
    public void logout(String authorization, String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            sessionRepository.findByTokenHash(hash(refreshToken)).ifPresent(session -> {
                session.setRevokedAt(Instant.now());
                session.setLastUsedAt(Instant.now());
            });
        }
        if (authorization != null && !authorization.isBlank()) {
            String raw = authorization.startsWith("Bearer ") ? authorization.substring(7) : authorization;
            try {
                Claims claims = jwtService.parse(raw);
                if (!revokedTokenRepository.existsByJti(claims.getId())) {
                    RevokedToken revoked = new RevokedToken();
                    revoked.setJti(claims.getId());
                    revoked.setExpiresAt(claims.getExpiration().toInstant());
                    revokedTokenRepository.save(revoked);
                }
            } catch (Exception ignored) {
                // An unreadable access token is already unusable.
            }
        }
        revokedTokenRepository.deleteByExpiresAtBefore(Instant.now());
    }

    @Transactional(readOnly = true)
    public UserView me(UserEntity user) {
        return view(user);
    }

    private Issued issue(UserEntity user) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        AuthSession session = new AuthSession();
        session.setUser(user);
        session.setTokenHash(hash(refresh));
        session.setExpiresAt(Instant.now().plus(properties.getJwt().getRefreshDays(), ChronoUnit.DAYS));
        session.setLastUsedAt(Instant.now());
        sessionRepository.save(session);
        LoginResponse response = new LoginResponse(jwtService.generate(user), "Bearer", jwtService.expirationMs(), view(user));
        return new Issued(response, refresh);
    }

    private UserView view(UserEntity user) {
        var settings = settingsService.get(user);
        return new UserView(user.getId(), user.getEmail(), settings.displayName(), settings.currency(), settings.theme());
    }

    private String hash(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            StringBuilder builder = new StringBuilder();
            for (byte value : digest) {
                builder.append(String.format("%02x", value));
            }
            return builder.toString();
        } catch (Exception error) {
            throw new IllegalStateException("Unable to hash refresh token", error);
        }
    }
}
