package com.example.backendgigsapp.service;

import com.example.backendgigsapp.security.TokenHash;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/** Single-use tokens of the links sent by email. */
@Service
public class AccountTokenService {

    public enum Purpose { CONFIRM_EMAIL, RESET_PASSWORD }

    /** User of a token, and address its link was sent to. */
    public record Owner(UUID userId, String email) {
    }

    private static final int TOKEN_BYTES = 32;

    private final JdbcClient jdbcClient;
    private final SecureRandom random = new SecureRandom();

    public AccountTokenService(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** Replaces the previous token of the same purpose: only the latest link works. */
    @Transactional
    public String create(UUID userId, String email, Purpose purpose, Duration lifetime) {
        jdbcClient.sql("delete from account_tokens where (user_id = :userId and purpose = :purpose) or expires_at < now()")
                .param("userId", userId)
                .param("purpose", purpose.name())
                .update();
        byte[] bytes = new byte[TOKEN_BYTES];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbcClient.sql("""
                        insert into account_tokens (token_hash, user_id, purpose, email, expires_at)
                        values (:hash, :userId, :purpose, :email, :expiresAt)
                        """)
                .param("hash", TokenHash.of(token))
                .param("userId", userId)
                .param("purpose", purpose.name())
                .param("email", email)
                .param("expiresAt", OffsetDateTime.now(ZoneOffset.UTC).plus(lifetime))
                .update();
        return token;
    }

    /** Deletes the token and returns its owner. Two simultaneous uses cannot both succeed. */
    @Transactional
    public Optional<Owner> consume(String token, Purpose purpose) {
        return jdbcClient.sql("""
                        delete from account_tokens
                        where token_hash = :hash and purpose = :purpose and expires_at > now()
                        returning user_id, email
                        """)
                .param("hash", TokenHash.of(token))
                .param("purpose", purpose.name())
                .query(Owner.class)
                .optional();
    }

    @Transactional
    public void deleteAll(UUID userId) {
        jdbcClient.sql("delete from account_tokens where user_id = :userId").param("userId", userId).update();
    }
}
