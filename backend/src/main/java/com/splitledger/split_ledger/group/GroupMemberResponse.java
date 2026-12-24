package com.splitledger.split_ledger.group;

public record GroupMemberResponse(Long userId, String name, String email, GroupRole role) {
}