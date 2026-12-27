package com.example.backendgigsapp.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

/** Tells which tokens still open a session. Closed sessions are in the database: they survive a restart. */
@Service
public class SessionService {

    private final JwtService jwtService;
    private final JdbcClient jdbcClient;

    public SessionService(JwtService jwtService, JdbcClient jdbcClient) {
        this.jwtService = jwtService;
        this.jdbcClient = jdbcClient;
    }

    /**
     * Returns the user of a valid token. The account is read every time, so that a logout, a deletion
     * or a new password closes the session at once.
     */
    public Optional<UUID> findUser(String token) {
        Claims claims;
        UUID userId;
        try {
            claims = jwtService.parseClaims(token);
            userId = UUID.fromString(claims.get("userId", String.class));
        } catch (JwtException | IllegalArgumentException | NullPointerException exception) {
            return Optional.empty();
        }
        return jdbcClient.sql("""
                        select u.id from users u
                        where u.id = :userId and u.session_version = :version
                          and not exists (select 1 from revoked_tokens r where r.token_hash = :hash)
                        """)
                .param("userId", userId)
                .param("version", jwtService.sessionVersion(claims))
                .param("hash", TokenHash.of(token))
                .query(UUID.class)
                .optional();
    }

    @Transactional
    public void close(String token) {
        Claims claims = jwtService.parseClaims(token);
        jdbcClient.sql("delete from revoked_tokens where expires_at < now()").update();
        jdbcClient.sql("""
                        insert into revoked_tokens (token_hash, user_id, expires_at)
                        values (:hash, :userId, :expiresAt) on conflict do nothing
                        """)
                .param("hash", TokenHash.of(token))
                .param("userId", UUID.fromString(claims.get("userId", String.class)))
                .param("expiresAt", claims.getExpiration().toInstant().atOffset(ZoneOffset.UTC))
                .update();
    }
}
