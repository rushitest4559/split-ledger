package com.splitledger.split_ledger.group;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.io.Serializable;

@Embeddable
public record GroupMemberId(
        @Column(name = "group_id") Long groupId,
        @Column(name = "user_id") Long userId) implements Serializable {
}