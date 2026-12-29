package com.splitledger.split_ledger.group;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/groups")
public class GroupController {

    private final GroupService groupService;

    public GroupController(GroupService groupService) {
        this.groupService = groupService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public GroupResponse create(@AuthenticationPrincipal Long userId,
                                @Valid @RequestBody CreateGroupRequest request) {
        return groupService.create(userId, request);
    }

    @GetMapping
    public List<GroupResponse> myGroups(@AuthenticationPrincipal Long userId) {
        return groupService.myGroups(userId);
    }

    @GetMapping("/{groupId}")
    public GroupDetailResponse details(@AuthenticationPrincipal Long userId,
                                    @PathVariable Long groupId) {
        return groupService.details(userId, groupId);
    }

    @PostMapping("/{groupId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public GroupMemberResponse addMember(@AuthenticationPrincipal Long userId,
                                         @PathVariable Long groupId,
                                         @Valid @RequestBody AddMemberRequest request) {
        return groupService.addMember(userId, groupId, request);
    }

    @DeleteMapping("/{groupId}/members/{memberId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@AuthenticationPrincipal Long userId,
                            @PathVariable Long groupId,
                            @PathVariable Long memberId) {
        groupService.removeMember(userId, groupId, memberId);
    }

    @DeleteMapping("/{groupId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteGroup(@AuthenticationPrincipal Long userId,
                            @PathVariable Long groupId) {
        groupService.deleteGroup(userId, groupId);
    }
}