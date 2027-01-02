package com.syndeo.backend.service;

import com.syndeo.backend.dto.GoogleLoginRequest;
import com.syndeo.backend.dto.LoginResponse;
import com.syndeo.backend.exception.InvalidCredentialsException;
import com.syndeo.backend.security.GoogleIdentity;
import com.syndeo.backend.security.GoogleIdentityVerifier;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.Locale;

@Service
public class GoogleAuthenticationService {

    private final JdbcTemplate jdbcTemplate;
    private final JwtService jwtService;
    private final GoogleIdentityVerifier googleIdentityVerifier;

    public GoogleAuthenticationService(
            JdbcTemplate jdbcTemplate,
            JwtService jwtService,
            GoogleIdentityVerifier googleIdentityVerifier) {
        this.jdbcTemplate = jdbcTemplate;
        this.jwtService = jwtService;
        this.googleIdentityVerifier = googleIdentityVerifier;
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

        long userId = findOrCreateUser(identity);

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

    @Transactional
    protected long findOrCreateUser(GoogleIdentity identity) {
        // 1. Existing link by Google subject.
        List<Long> linked = jdbcTemplate.queryForList(
                "SELECT id FROM users WHERE google_sub = ?",
                Long.class,
                identity.sub());

        if (!linked.isEmpty()) {
            return linked.get(0);
        }

        // 2. Safe linking for legacy accounts with the same verified email
        //    and no Google identity attached yet.
        List<Long> legacy = jdbcTemplate.queryForList(
                "SELECT id FROM users WHERE LOWER(email) = ? AND google_sub IS NULL",
                Long.class,
                identity.email());

        if (!legacy.isEmpty()) {
            int updated = jdbcTemplate.update(
                    "UPDATE users SET google_sub = ? WHERE id = ? AND google_sub IS NULL",
                    identity.sub(),
                    legacy.get(0));

            if (updated == 1) {
                return legacy.get(0);
            }
        }

        // 3. Refuse if the email is already attached to another Google identity.
        Integer existingByEmail = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE LOWER(email) = ?",
                Integer.class,
                identity.email());

        if (existingByEmail != null && existingByEmail > 0) {
            throw new InvalidCredentialsException();
        }

        // 4. Create a new basic Syndeo account.
        try {
            KeyHolder keyHolder = new GeneratedKeyHolder();

            jdbcTemplate.update(connection -> {
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO users (email, google_sub) VALUES (?, ?)",
                        Statement.RETURN_GENERATED_KEYS);

                statement.setString(1, identity.email());
                statement.setString(2, identity.sub());

                return statement;
            }, keyHolder);

            if (keyHolder.getKey() == null) {
                throw new IllegalStateException(
                        "User creation did not return a generated ID.");
            }

            long userId = keyHolder.getKey().longValue();

            String displayName = identity.name();
            if (displayName == null || displayName.isBlank()) {
                displayName = identity.email();
                int atIndex = displayName.indexOf('@');
                if (atIndex > 0) {
                    displayName = displayName.substring(0, atIndex);
                }
            }
            displayName = displayName.trim();
            if (displayName.isBlank()) {
                displayName = "SYNDEO member";
            }
            if (displayName.length() > 120) {
                displayName = displayName.substring(0, 120);
            }

            jdbcTemplate.update(
                    "INSERT INTO profiles (user_id, display_name) VALUES (?, ?)",
                    userId,
                    displayName);

            // Preserve the existing account-type requirement with a sensible default.
            Integer accountTypeExists = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM account_types WHERE code = ?",
                    Integer.class,
                    "STUDENT");

            if (accountTypeExists != null && accountTypeExists > 0) {
                jdbcTemplate.update(
                        "INSERT INTO user_account_types (user_id, account_type_code) VALUES (?, ?)",
                        userId,
                        "STUDENT");
            }

            return userId;

        } catch (DuplicateKeyException exception) {
            // Another request may have created the same Google identity.
            List<Long> retry = jdbcTemplate.queryForList(
                    "SELECT id FROM users WHERE google_sub = ?",
                    Long.class,
                    identity.sub());

            if (!retry.isEmpty()) {
                return retry.get(0);
            }

            throw new InvalidCredentialsException();
        }
    }
}
