package com.example.backendgigsapp.security;

import com.example.backendgigsapp.config.AccountProperties;
import com.example.backendgigsapp.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Checks passwords, with a limited number of attempts per source. Unknown logins count too, so that
 * the limit does not reveal which accounts exist.
 */
@Component
public class PasswordVerifier extends RateLimiter {

    private final PasswordEncoder passwordEncoder;
    /** Compared when the login is unknown: an answer that comes sooner would tell it. */
    private final String unknownHash;

    public PasswordVerifier(PasswordEncoder passwordEncoder, AccountProperties properties) {
        super(properties.maxPasswordAttempts(), properties.passwordAttemptsWindow());
        this.passwordEncoder = passwordEncoder;
        this.unknownHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /** Who types the password. Each source has its own count, so that strangers cannot block the owner. */
    public record Source(String key) {

        /** Anyone, from a browser that never logged in to this account. */
        public static Source stranger(String login) {
            return new Source("login:" + login.trim());
        }

        /** A browser where the owner has already logged in. */
        public static Source device(String deviceId) {
            return new Source("device:" + deviceId);
        }

        /** Someone in an open session, who confirms a sensitive change. */
        public static Source session(UUID userId) {
            return new Source("session:" + userId);
        }
    }

    /** The hash is null when the login is unknown. */
    public boolean matches(Source source, String password, String passwordHash) {
        if (!tryAcquire(source.key())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Too many attempts. Try again later or reset your password.");
        }
        boolean matches = passwordEncoder.matches(password, passwordHash == null ? unknownHash : passwordHash);
        if (passwordHash == null || !matches) {
            return false;
        }
        reset(source);
        return true;
    }

    public void reset(Source source) {
        reset(source.key());
    }
}
