package com.syndeo.backend.service;

import com.syndeo.backend.dto.GoogleLoginRequest;
import com.syndeo.backend.dto.LoginResponse;
import com.syndeo.backend.exception.InvalidCredentialsException;
import com.syndeo.backend.security.GoogleIdentity;
import com.syndeo.backend.security.GoogleIdentityVerifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthenticationServiceTest {

    private JdbcTemplate jdbcTemplate;
    private JwtService jwtService;
    private GoogleIdentityVerifier verifier;
    private AuthenticationService authenticationService;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        jwtService = mock(JwtService.class);
        verifier = mock(GoogleIdentityVerifier.class);
        authenticationService =
                new AuthenticationService(jdbcTemplate, jwtService, verifier);
    }

    private GoogleIdentity identity(String sub, String email) {
        return new GoogleIdentity(sub, email, true, "Test User", null);
    }

    @Test
    void authenticatesExistingGoogleUser() {
        when(verifier.verify("valid-token"))
                .thenReturn(identity("google-sub-1", "user@example.com"));

        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("google-sub-1")))
                .thenReturn(List.of(42L));
        when(jdbcTemplate.queryForObject(
                contains("is_active"), eq(Boolean.class), eq(42L)))
                .thenReturn(true);
        when(jwtService.generateToken(42L)).thenReturn("test.jwt.token");
        when(jwtService.getExpirationSeconds()).thenReturn(900L);

        LoginResponse response =
                authenticationService.authenticate("valid-token");

        assertEquals(42L, response.userId());
        assertEquals("test.jwt.token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(900L, response.expiresIn());
    }

    @Test
    void rejectsInvalidGoogleToken() {
        when(verifier.verify("bad-token"))
                .thenThrow(new InvalidCredentialsException());

        assertThrows(
                InvalidCredentialsException.class,
                () -> authenticationService.authenticate("bad-token"));

        verify(jwtService, never()).generateToken(anyLong());
    }

    @Test
    void rejectsInactiveAccount() {
        when(verifier.verify("valid-token"))
                .thenReturn(identity("google-sub-1", "user@example.com"));

        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("google-sub-1")))
                .thenReturn(List.of(42L));
        when(jdbcTemplate.queryForObject(
                contains("is_active"), eq(Boolean.class), eq(42L)))
                .thenReturn(false);

        assertThrows(
                InvalidCredentialsException.class,
                () -> authenticationService.authenticate("valid-token"));

        verify(jwtService, never()).generateToken(anyLong());
    }

    @Test
    void loginRequestDelegatesToAuthenticate() {
        when(verifier.verify("valid-token"))
                .thenReturn(identity("google-sub-1", "user@example.com"));

        when(jdbcTemplate.queryForList(
                contains("WHERE google_sub = ?"), eq(Long.class), eq("google-sub-1")))
                .thenReturn(List.of(42L));
        when(jdbcTemplate.queryForObject(
                contains("is_active"), eq(Boolean.class), eq(42L)))
                .thenReturn(true);
        when(jwtService.generateToken(42L)).thenReturn("test.jwt.token");
        when(jwtService.getExpirationSeconds()).thenReturn(900L);

        LoginResponse response =
                authenticationService.login(new GoogleLoginRequest("valid-token", null, null, null));

        assertEquals("test.jwt.token", response.accessToken());
    }
}
