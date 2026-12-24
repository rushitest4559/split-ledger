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
}