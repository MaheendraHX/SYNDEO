package com.syndeo.backend.dto;

import jakarta.validation.constraints.Size;

public record GoogleLoginRequest(
        @Size(max = 8192, message = "Google ID token is too long.")
        String idToken,

        @Size(max = 8192, message = "Google ID token is too long.")
        String credential,

        @Size(max = 8192, message = "Google ID token is too long.")
        String token,

        @Size(max = 8192, message = "Google ID token is too long.")
        String id_token
) {
    public String resolvedToken() {
        if (idToken != null && !idToken.isBlank()) return idToken;
        if (credential != null && !credential.isBlank()) return credential;
        if (token != null && !token.isBlank()) return token;
        if (id_token != null && !id_token.isBlank()) return id_token;
        return null;
    }
}
