package com.syndeo.backend.controller;

import com.syndeo.backend.dto.GoogleLoginRequest;
import com.syndeo.backend.dto.LoginResponse;
import com.syndeo.backend.service.GoogleAuthenticationService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final GoogleAuthenticationService googleAuthenticationService;

    public AuthController(
            GoogleAuthenticationService googleAuthenticationService) {
        this.googleAuthenticationService = googleAuthenticationService;
    }

    @PostMapping("/google")
    public ResponseEntity<LoginResponse> google(
            @Valid @RequestBody GoogleLoginRequest request) {

        LoginResponse response =
                googleAuthenticationService.login(request);

        return ResponseEntity.ok(response);
    }
}
