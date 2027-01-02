package com.syndeo.backend.service;

import com.syndeo.backend.dto.GoogleLoginRequest;
import com.syndeo.backend.dto.LoginResponse;
import com.syndeo.backend.exception.InvalidCredentialsException;
import com.syndeo.backend.security.GoogleIdentity;
import com.syndeo.backend.security.GoogleIdentityVerifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class GoogleAuthenticationService {

    private final JdbcTemplate jdbcTemplate;
    private final JwtService jwtService;
    private final GoogleIdentityVerifier googleIdentityVerifier;
    private final GoogleUserAccountService googleUserAccountService;

    public GoogleAuthenticationService(
            JdbcTemplate jdbcTemplate,
            JwtService jwtService,
            GoogleIdentityVerifier googleIdentityVerifier,
            GoogleUserAccountService googleUserAccountService) {
        this.jdbcTemplate = jdbcTemplate;
        this.jwtService = jwtService;
        this.googleIdentityVerifier = googleIdentityVerifier;
        this.googleUserAccountService = googleUserAccountService;
    }

    public LoginResponse login(GoogleLoginRequest request) {
        if (request == null || request.resolvedToken() == null
                || request.resolvedToken().isBlank()) {
            throw new IllegalArgumentException(
                    "Google ID token is required.");
        }
        return authenticate(request.resolvedToken());
    }

    public LoginResponse authenticate(String idToken) {
        GoogleIdentity identity = googleIdentityVerifier.verify(idToken);

        long userId = googleUserAccountService.findOrCreateUser(identity);

        Boolean active = jdbcTemplate.queryForObject(
                "SELECT is_active FROM users WHERE id = ?",
                Boolean.class,
                userId);

        if (!Boolean.TRUE.equals(active)) {
            throw new InvalidCredentialsException();
        }

        String token = jwtService.generateToken(userId);

        return new LoginResponse(
                userId,
                token,
                "Bearer",
                jwtService.getExpirationSeconds());
    }

    public LoginResponse authenticateWithGoogle(String idToken) {
        return authenticate(idToken);
    }

    public LoginResponse loginWithGoogle(String idToken) {
        return authenticate(idToken);
    }
}
