package com.syndeo.backend.service;

import com.syndeo.backend.exception.InvalidCredentialsException;
import com.syndeo.backend.security.GoogleIdentity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GoogleUserAccountServiceTest {

    private JdbcTemplate jdbcTemplate;
    private GoogleUserAccountService service;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        service = new GoogleUserAccountService(jdbcTemplate);
    }

    private GoogleIdentity identity(String sub, String email) {
        return new GoogleIdentity(sub, email, true, "Test User", null);
    }

    @Test
    void returnsExistingGoogleLinkedAccount() {
        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("sub-1")))
                .thenReturn(List.of(42L));

        long userId = service.findOrCreateUser(identity("sub-1", "user@example.com"));

        assertEquals(42L, userId);
        verify(jdbcTemplate, never()).update(contains("INSERT INTO users"), any(), any());
    }

    @Test
    void createsNewAccountAndProfileWithStudentType() {
        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("sub-2")))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForList(
                contains("google_sub IS NULL"), eq(Long.class), eq("new@example.com")))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForObject(
                contains("COUNT(*) FROM users WHERE LOWER(email)"), eq(Integer.class), eq("new@example.com")))
                .thenReturn(0);
        when(jdbcTemplate.update(any(PreparedStatementCreator.class), any(KeyHolder.class)))
                .thenAnswer(invocation -> {
                    KeyHolder keyHolder = invocation.getArgument(1);
                    keyHolder.getKeyList().add(java.util.Map.of("GENERATED_KEY", 42L));
                    return 1;
                });
        when(jdbcTemplate.update(contains("INSERT INTO profiles"), eq(42L), eq("Test User")))
                .thenReturn(1);
        when(jdbcTemplate.queryForObject(
                contains("COUNT(*) FROM account_types"), eq(Integer.class), eq("STUDENT")))
                .thenReturn(1);
        when(jdbcTemplate.update(contains("INSERT INTO user_account_types"), eq(42L), eq("STUDENT")))
                .thenReturn(1);

        long userId = service.findOrCreateUser(identity("sub-2", "new@example.com"));

        assertEquals(42L, userId);
        verify(jdbcTemplate).update(contains("INSERT INTO profiles"), eq(42L), eq("Test User"));
        verify(jdbcTemplate).update(contains("INSERT INTO user_account_types"), eq(42L), eq("STUDENT"));
    }

    @Test
    void linksLegacyAccountSafely() {
        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("sub-3")))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForList(
                contains("google_sub IS NULL"), eq(Long.class), eq("legacy@example.com")))
                .thenReturn(List.of(7L));
        when(jdbcTemplate.update(
                contains("UPDATE users SET google_sub"), eq("sub-3"), eq(7L)))
                .thenReturn(1);

        long userId = service.findOrCreateUser(identity("sub-3", "legacy@example.com"));

        assertEquals(7L, userId);
    }

    @Test
    void refusesConflictingGoogleIdentity() {
        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("sub-4")))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForList(
                contains("google_sub IS NULL"), eq(Long.class), eq("taken@example.com")))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForObject(
                contains("COUNT(*) FROM users WHERE LOWER(email)"), eq(Integer.class), eq("taken@example.com")))
                .thenReturn(1);

        assertThrows(
                InvalidCredentialsException.class,
                () -> service.findOrCreateUser(identity("sub-4", "taken@example.com")));
    }

    @Test
    void handlesDuplicateGoogleSubject() {
        AtomicInteger calls = new AtomicInteger();

        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("sub-5")))
                .thenAnswer(invocation -> {
                    if (calls.getAndIncrement() == 0) {
                        return List.of();
                    }
                    return List.of(99L);
                });
        when(jdbcTemplate.queryForList(
                contains("google_sub IS NULL"), eq(Long.class), eq("dup@example.com")))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForObject(
                contains("COUNT(*) FROM users WHERE LOWER(email)"), eq(Integer.class), eq("dup@example.com")))
                .thenReturn(0);
        when(jdbcTemplate.update(any(PreparedStatementCreator.class), any(KeyHolder.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));

        long userId = service.findOrCreateUser(identity("sub-5", "dup@example.com"));

        assertEquals(99L, userId);
    }

    @Test
    void rollsBackWhenProfileCreationFails() {
        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("sub-6")))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForList(
                contains("google_sub IS NULL"), eq(Long.class), eq("fail@example.com")))
                .thenReturn(List.of());
        when(jdbcTemplate.queryForObject(
                contains("COUNT(*) FROM users WHERE LOWER(email)"), eq(Integer.class), eq("fail@example.com")))
                .thenReturn(0);
        when(jdbcTemplate.update(any(PreparedStatementCreator.class), any(KeyHolder.class)))
                .thenAnswer(invocation -> {
                    KeyHolder keyHolder = invocation.getArgument(1);
                    keyHolder.getKeyList().add(java.util.Map.of("GENERATED_KEY", 42L));
                    return 1;
                });
        when(jdbcTemplate.update(contains("INSERT INTO profiles"), eq(42L), anyString()))
                .thenThrow(new RuntimeException("profile failed"));

        assertThrows(
                RuntimeException.class,
                () -> service.findOrCreateUser(identity("sub-6", "fail@example.com")));
    }

    @Test
    void repeatedLoginReturnsSameAccount() {
        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("sub-7")))
                .thenReturn(List.of(5L));

        assertEquals(5L, service.findOrCreateUser(identity("sub-7", "repeat@example.com")));
        assertEquals(5L, service.findOrCreateUser(identity("sub-7", "repeat@example.com")));
    }

    @Test
    void legacyLinkingRaceRequeriesBySub() {
        AtomicInteger googleSubCalls = new AtomicInteger();
        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("sub-8")))
                .thenAnswer(invocation ->
                        googleSubCalls.getAndIncrement() == 0
                                ? List.of()
                                : List.of(8L));
        when(jdbcTemplate.queryForList(
                contains("google_sub IS NULL"), eq(Long.class), eq("race@example.com")))
                .thenReturn(List.of(8L));
        when(jdbcTemplate.update(
                contains("UPDATE users SET google_sub"), eq("sub-8"), eq(8L)))
                .thenReturn(0);

        long userId = service.findOrCreateUser(identity("sub-8", "race@example.com"));

        assertEquals(8L, userId);
    }
}
