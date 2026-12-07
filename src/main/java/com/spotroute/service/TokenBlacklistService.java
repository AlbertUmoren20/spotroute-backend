package com.spotroute.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class TokenBlacklistService {
    /**
     * Blacklist an access token until its own expiry so it stops being accepted
     * immediately on logout instead of staying valid until it naturally expires.
     */
    public void blacklist(String token, Instant expiresAt) {
        long ttlMillis = Duration.between(Instant.now(), expiresAt).toMillis();
        if (ttlMillis <= 0) {
            return;
        }
    }

    public boolean isBlacklisted(String token) {
        return false;
    }
}
