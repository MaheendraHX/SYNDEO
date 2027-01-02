package com.syndeo.backend.service;

import com.syndeo.backend.security.GoogleIdentityVerifier;
import com.syndeo.backend.security.GoogleIdTokenVerifierAdapter;
import org.springframework.jdbc.core.JdbcTemplate;

public class GoogleAuthService extends GoogleAuthenticationService {

    public GoogleAuthService(
            JdbcTemplate jdbcTemplate,
            JwtService jwtService) {
        super(jdbcTemplate, jwtService,
                new GoogleIdTokenVerifierAdapter(""),
                new GoogleUserAccountService(jdbcTemplate));
    }

    public GoogleAuthService(
            JdbcTemplate jdbcTemplate,
            JwtService jwtService,
            GoogleIdentityVerifier googleIdentityVerifier) {
        super(jdbcTemplate, jwtService, googleIdentityVerifier,
                new GoogleUserAccountService(jdbcTemplate));
    }

    public GoogleAuthService(
            JdbcTemplate jdbcTemplate,
            JwtService jwtService,
            GoogleIdentityVerifier googleIdentityVerifier,
            GoogleUserAccountService googleUserAccountService) {
        super(jdbcTemplate, jwtService, googleIdentityVerifier,
                googleUserAccountService);
    }
}
