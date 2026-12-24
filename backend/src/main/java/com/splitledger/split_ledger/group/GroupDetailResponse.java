package com.splitledger.split_ledger.group;

import java.time.Instant;
import java.util.List;

public record GroupDetailResponse(Long id, String name, GroupRole myRole,
                                  Instant createdAt, List<GroupMemberResponse> members) {
}