package com.splitledger.split_ledger.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

import com.splitledger.split_ledger.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository repository;
    private final long refreshDays;

    public RefreshTokenService(RefreshTokenRepository repository,
                               @Value("${app.jwt.refresh-token-days}") long refreshDays) {
        this.repository = repository;
        this.refreshDays = refreshDays;
    }

    /** Creates a token, stores only its hash, returns the raw token (shown once). */
    public String create(Long userId) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        Instant expiresAt = Instant.now().plus(Duration.ofDays(refreshDays));
        repository.save(new RefreshToken(userId, hash(raw), expiresAt));
        return raw;
    }

    public static String hash(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Validates the token, revokes it (rotation) and returns the user id. */
    @Transactional
    public Long consume(String raw) {
        RefreshToken token = repository.findByTokenHash(hash(raw))
                .filter(t -> t.getRevokedAt() == null)
                .filter(t -> t.getExpiresAt().isAfter(Instant.now()))
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid refresh token"));
        token.setRevokedAt(Instant.now());
        return token.getUserId();
    }

    /** Logout: revokes the token if it exists. Unknown or already revoked tokens are ignored. */
    @Transactional
    public void revoke(String raw) {
        repository.findByTokenHash(hash(raw))
                .filter(t -> t.getRevokedAt() == null)
                .ifPresent(t -> t.setRevokedAt(Instant.now()));
    }
}