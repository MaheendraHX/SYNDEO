package com.syndeo.backend.security;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.syndeo.backend.exception.InvalidCredentialsException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.List;

@Component
public class GoogleIdTokenVerifierAdapter implements GoogleIdentityVerifier {

    private final GoogleIdTokenVerifier verifier;
    private final String clientId;

    public GoogleIdTokenVerifierAdapter(
            @Value("${syndeo.google.client-id:}") String clientId) {
        this.clientId = clientId == null ? "" : clientId.trim();

        GoogleIdTokenVerifier.Builder builder =
                new GoogleIdTokenVerifier.Builder(
                        new NetHttpTransport(),
                        GsonFactory.getDefaultInstance());

        if (!this.clientId.isBlank()) {
            builder.setAudience(List.of(this.clientId));
        }

        // Accept both issuer forms used by Google ID tokens.
        builder.setIssuers(List.of(
                "https://accounts.google.com",
                "accounts.google.com"));

        this.verifier = builder.build();
    }

    @Override
    public GoogleIdentity verify(String idToken) {
        if (idToken == null || idToken.isBlank()) {
            throw new InvalidCredentialsException();
        }

        if (clientId.isBlank()) {
            throw new IllegalStateException(
                    "Google Client ID is not configured.");
        }

        try {
            GoogleIdToken googleIdToken = verifier.verify(idToken);

            if (googleIdToken == null) {
                throw new InvalidCredentialsException();
            }

            GoogleIdToken.Payload payload = googleIdToken.getPayload();

            String sub = payload.getSubject();
            String email = payload.getEmail();
            Boolean emailVerified = payload.getEmailVerified();

            if (sub == null || sub.isBlank()) {
                throw new InvalidCredentialsException();
            }

            if (email == null || email.isBlank()) {
                throw new InvalidCredentialsException();
            }

            if (!Boolean.TRUE.equals(emailVerified)) {
                throw new InvalidCredentialsException();
            }

            return new GoogleIdentity(
                    sub,
                    email.trim().toLowerCase(java.util.Locale.ROOT),
                    true,
                    (String) payload.get("name"),
                    (String) payload.get("picture"));

        } catch (GeneralSecurityException | IOException exception) {
            throw new InvalidCredentialsException();
        } catch (RuntimeException exception) {
            throw new InvalidCredentialsException();
        }
    }
}
