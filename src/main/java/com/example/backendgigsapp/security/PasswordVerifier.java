package com.example.backendgigsapp.security;

import com.example.backendgigsapp.config.AccountProperties;
import com.example.backendgigsapp.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Checks passwords, with a limited number of attempts per login. Unknown logins count too, so that
 * the limit does not reveal which accounts exist.
 */
@Component
public class PasswordVerifier extends RateLimiter {

    private final PasswordEncoder passwordEncoder;

    public PasswordVerifier(PasswordEncoder passwordEncoder, AccountProperties properties) {
        super(properties.maxPasswordAttempts(), properties.passwordAttemptsWindow());
        this.passwordEncoder = passwordEncoder;
    }

    /** The hash is null when the login is unknown. */
    public boolean matches(String login, String password, String passwordHash) {
        if (!tryAcquire(login)) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Too many attempts. Try again later or reset your password.");
        }
        if (passwordHash == null || !passwordEncoder.matches(password, passwordHash)) {
            return false;
        }
        reset(login);
        return true;
    }
}
