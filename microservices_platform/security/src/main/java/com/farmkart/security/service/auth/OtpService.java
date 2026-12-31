package com.farmkart.security.service.auth;

/**
 * One-time-password store: generation, verification and invalidation with
 * rate limiting and lockout. Keys are channel-scoped identifiers such as a
 * mobile number or email address.
 */
public interface OtpService {

    /** Generates an OTP for the key, stores it with a TTL and returns it. */
    String generateAndStore(String key);

    /** Verifies the OTP for the key; counts failed attempts toward lockout. */
    boolean verify(String key, String otp);

    /** Removes any stored OTP and attempt counters for the key. */
    void invalidate(String key);
}
