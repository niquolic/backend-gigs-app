package com.example.backendgigsapp.security;

import com.example.backendgigsapp.entity.UsersEntity;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

/**
 * Recognises the browsers where a user has already logged in. Logins are public: without this, anyone could
 * block an account by typing wrong passwords. A known device has its own number of attempts.
 * The token never opens a session: the password is still needed.
 */
@Service
public class DeviceTokenService {

    private static final Duration LIFETIME = Duration.ofDays(365);

    private final JwtService jwtService;

    public DeviceTokenService(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    public String create(UsersEntity user) {
        return jwtService.generateDeviceToken(user.getId(), user.getSessionVersion(), LIFETIME);
    }

    /** Returns the ID of the device when it is known for this user. A new password forgets every device. */
    public Optional<String> findDevice(String token, UsersEntity user) {
        if (token == null || token.isBlank() || user == null) {
            return Optional.empty();
        }
        try {
            Claims claims = jwtService.parseClaims(token);
            UUID owner = UUID.fromString(claims.get(JwtService.DEVICE_OF, String.class));
            boolean known = owner.equals(user.getId()) && jwtService.sessionVersion(claims) == user.getSessionVersion();
            return known ? Optional.of(claims.getId()) : Optional.empty();
        } catch (JwtException | IllegalArgumentException | NullPointerException exception) {
            return Optional.empty();
        }
    }
}
