package com.syndeo.backend.service;

import com.syndeo.backend.exception.InvalidCredentialsException;
import com.syndeo.backend.security.GoogleIdentity;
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
public class GoogleUserAccountService {

    private final JdbcTemplate jdbcTemplate;

    public GoogleUserAccountService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public long findOrCreateUser(GoogleIdentity identity) {
        // 1. Already linked Google identity.
        List<Long> linked = jdbcTemplate.queryForList(
                "SELECT id FROM users WHERE google_sub = ?",
                Long.class,
                identity.sub());

        if (!linked.isEmpty()) {
            return linked.get(0);
        }

        // 2. Safe legacy linking for an account with the same verified email
        //    and no Google identity attached yet.
        List<Long> legacy = jdbcTemplate.queryForList(
                "SELECT id FROM users WHERE LOWER(email) = ? AND google_sub IS NULL",
                Long.class,
                identity.email());

        if (!legacy.isEmpty()) {
            long legacyId = legacy.get(0);

            int updated = jdbcTemplate.update(
                    "UPDATE users SET google_sub = ? WHERE id = ? AND google_sub IS NULL",
                    identity.sub(),
                    legacyId);

            if (updated == 1) {
                return legacyId;
            }

            // Another transaction may have linked this identity concurrently.
            List<Long> concurrentlyLinked = jdbcTemplate.queryForList(
                    "SELECT id FROM users WHERE google_sub = ?",
                    Long.class,
                    identity.sub());

            if (!concurrentlyLinked.isEmpty()) {
                return concurrentlyLinked.get(0);
            }

            // The legacy account is now linked to a different Google identity.
            throw new InvalidCredentialsException();
        }

        // 3. Refuse if the email belongs to an account with a different
        //    Google identity.
        Integer existingByEmail = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM users WHERE LOWER(email) = ?",
                Integer.class,
                identity.email());

        if (existingByEmail != null && existingByEmail > 0) {
            throw new InvalidCredentialsException();
        }

        // 4. Create a new basic Syndeo account and profile together.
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
