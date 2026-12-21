package com.splitledger.split_ledger.auth;

public record LoginResponse(String accessToken, String refreshToken,
                            String tokenType, long expiresInSeconds) {}