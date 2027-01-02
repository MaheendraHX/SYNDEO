package com.syndeo.backend.security;

public interface GoogleIdentityVerifier {

    GoogleIdentity verify(String idToken);
}
