package com.splitledger.split_ledger.group;

import com.splitledger.split_ledger.audit.AuditAction;
import com.splitledger.split_ledger.audit.AuditService;
import com.splitledger.split_ledger.common.ApiException;
import com.splitledger.split_ledger.user.UserRepository;
import com.splitledger.split_ledger.user.UserStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import com.splitledger.split_ledger.user.User;

@Service
public class GroupService {

    private final ExpenseGroupRepository groups;
    private final GroupMemberRepository members;
    private final UserRepository users;
    private final AuditService auditService;

    public GroupService(ExpenseGroupRepository groups, GroupMemberRepository members,
                        UserRepository users, AuditService auditService) {
        this.groups = groups;
        this.members = members;
        this.users = users;
        this.auditService = auditService;
    }

    @Transactional
    public GroupResponse create(Long userId, CreateGroupRequest request) {
        requireActiveUser(userId);

        ExpenseGroup group = groups.save(new ExpenseGroup(request.name().trim(), userId));
        members.save(new GroupMember(group.getId(), userId, GroupRole.ADMIN));
        auditService.log(userId, group.getId(), AuditAction.GROUP_CREATED,
                "GROUP", group.getId(), null, Map.of("name", group.getName()));

        return new GroupResponse(group.getId(), group.getName(),
                GroupRole.ADMIN, group.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<GroupResponse> myGroups(Long userId) {
        requireActiveUser(userId);
        return members.findMyGroups(userId);
    }

    private void requireActiveUser(Long userId) {
        users.findById(userId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        "User not found or disabled"));
    }

    @Transactional(readOnly = true)
    public GroupDetailResponse details(Long userId, Long groupId) {
        requireActiveUser(userId);
        GroupMember me = requireMember(groupId, userId);
        ExpenseGroup group = groups.findById(groupId).orElseThrow();

        return new GroupDetailResponse(group.getId(), group.getName(), me.getRole(),
                group.getCreatedAt(), members.findActiveMembers(groupId));
    }

    private GroupMember requireMember(Long groupId, Long userId) {
        return members.findActiveMembership(groupId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                        "You do not have access to this group"));
    }

        @Transactional
    public GroupMemberResponse addMember(Long userId, Long groupId, AddMemberRequest request) {
        requireActiveUser(userId);
        if (requireMember(groupId, userId).getRole() != GroupRole.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the owner can add members");
        }

        User target = users.findByEmail(request.email())
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));

        GroupMember existing = members
                .findById(new GroupMemberId(groupId, target.getId()))
                .orElse(null);

        if (existing == null) {
            members.save(new GroupMember(groupId, target.getId(), GroupRole.MEMBER));
        } else if (existing.isActive()) {
            throw new ApiException(HttpStatus.CONFLICT, "User is already a member");
        } else {
            existing.rejoin(); // saved automatically at commit
        }

        auditService.log(userId, groupId, AuditAction.GROUP_MEMBER_ADDED,
                "GROUP_MEMBER", target.getId(), null,
                Map.of("userId", target.getId(), "role", GroupRole.MEMBER.name()));

        return new GroupMemberResponse(target.getId(), target.getName(),
                target.getEmail(), GroupRole.MEMBER);
    }

    @Transactional
    public void removeMember(Long userId, Long groupId, Long targetId) {
        requireActiveUser(userId);
        GroupMember me = requireMember(groupId, userId);
        boolean self = userId.equals(targetId);
        boolean owner = me.getRole() == GroupRole.ADMIN;

        if (!self && !owner) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the owner can remove other members");
        }
        if (self && owner) {
            throw new ApiException(HttpStatus.CONFLICT, "Owner cannot leave the group");
        }

        GroupMember target = self ? me : members.findActiveMembership(groupId, targetId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Member not found"));
        target.leave(); // saved automatically at commit

        auditService.log(userId, groupId,
                self ? AuditAction.GROUP_MEMBER_LEFT : AuditAction.GROUP_MEMBER_REMOVED,
                "GROUP_MEMBER", targetId,
                Map.of("userId", targetId, "role", target.getRole().name()), null);
    }

    @Transactional
    public void deleteGroup(Long userId, Long groupId) {
        requireActiveUser(userId);
        if (requireMember(groupId, userId).getRole() != GroupRole.ADMIN) {
            throw new ApiException(HttpStatus.FORBIDDEN, "Only the owner can delete the group");
        }

        ExpenseGroup group = groups.findById(groupId).orElseThrow();
        group.delete(); // saved automatically at commit

        auditService.log(userId, groupId, AuditAction.GROUP_DELETED,
                "GROUP", groupId, Map.of("name", group.getName()), null);
    }
}