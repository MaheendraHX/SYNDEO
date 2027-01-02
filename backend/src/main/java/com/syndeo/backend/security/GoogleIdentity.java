package com.syndeo.backend.security;

public record GoogleIdentity(
        String sub,
        String email,
        boolean emailVerified,
        String name,
        String pictureUrl
) {
}
