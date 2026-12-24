package com.splitledger.split_ledger.group;

import java.time.Instant;

public record GroupResponse(Long id, String name, GroupRole myRole, Instant createdAt) {
}