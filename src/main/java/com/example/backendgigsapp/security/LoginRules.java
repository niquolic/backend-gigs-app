package com.example.backendgigsapp.security;

import com.example.backendgigsapp.exception.ApiException;
import org.springframework.http.HttpStatus;

import java.util.regex.Pattern;

/**
 * Logins appear in the address of public profiles: only characters that never need escaping, and never an
 * email address. Older accounts can have any login: they still work, but cannot be made public as they are.
 */
public final class LoginRules {

    private static final Pattern SHAREABLE = Pattern.compile("[A-Za-z0-9](?:[A-Za-z0-9._-]{1,28})[A-Za-z0-9]");

    private LoginRules() {
    }

    public static boolean isShareable(String login) {
        return SHAREABLE.matcher(login).matches();
    }

    public static void requireShareable(String login) {
        if (!isShareable(login)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LOGIN_INVALID",
                    "A login has 3 to 30 letters without accents, digits, dots, dashes or underscores, "
                            + "and starts and ends with a letter or a digit.");
        }
    }
}
