package com.splitledger.split_ledger.group;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "group_members")
public class GroupMember {

    @EmbeddedId
    private GroupMemberId id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private GroupRole role;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "left_at")
    private Instant leftAt;

    protected GroupMember() {}

    public GroupMember(Long groupId, Long userId, GroupRole role) {
        this.id = new GroupMemberId(groupId, userId);
        this.role = role;
        this.joinedAt = Instant.now();
    }

    public void rejoin() {
        this.role = GroupRole.MEMBER;
        this.joinedAt = Instant.now();
        this.leftAt = null;
    }

    public void leave() {
        this.leftAt = Instant.now();
    }

    public GroupRole getRole() { return role; }

    public boolean isActive() { return leftAt == null; }
}