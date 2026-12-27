package com.example.backendgigsapp.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;
import java.util.UUID;

@Component
public class JwtService {

    private static final String SESSION_VERSION = "sessionVersion";
    /** Not "userId": a device token must never be read as a session. */
    static final String DEVICE_OF = "deviceOf";

    private final SecretKey signingKey;
    private final long jwtExpirationMs;

    public JwtService(
            @Value("${jwt.secret}") String jwtSecret,
            @Value("${jwt.expiration-ms}") long jwtExpirationMs) {
        if (jwtSecret == null || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException(
                    "jwt.secret must contain at least 32 bytes of random data. " +
                    "Configure a strong secret in your secret manager.");
        }
        if (jwtExpirationMs <= 0) {
            throw new IllegalStateException("jwt.expiration-ms must be greater than zero.");
        }
        this.signingKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.jwtExpirationMs = jwtExpirationMs;
    }

    public String generateToken(String login, UUID userId, int sessionVersion) {
        Date now = new Date();
        return Jwts.builder()
                .subject(login)
                .claim("userId", userId.toString())
                .claim(SESSION_VERSION, sessionVersion)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + jwtExpirationMs))
                .signWith(signingKey)
                .compact();
    }

    public String generateDeviceToken(UUID userId, int sessionVersion, Duration lifetime) {
        Date now = new Date();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .claim(DEVICE_OF, userId.toString())
                .claim(SESSION_VERSION, sessionVersion)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + lifetime.toMillis()))
                .signWith(signingKey)
                .compact();
    }

    /** Tokens created before session versions existed belong to version 0. */
    public int sessionVersion(Claims claims) {
        Integer version = claims.get(SESSION_VERSION, Integer.class);
        return version == null ? 0 : version;
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }
}
