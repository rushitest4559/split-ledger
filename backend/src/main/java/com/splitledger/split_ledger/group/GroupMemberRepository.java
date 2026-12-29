package com.splitledger.split_ledger.group;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.List;

public interface GroupMemberRepository extends JpaRepository<GroupMember, GroupMemberId> {

    @Query("""
            select new com.splitledger.split_ledger.group.GroupResponse(
                g.id, g.name, m.role, g.createdAt)
            from GroupMember m join ExpenseGroup g on g.id = m.id.groupId
            where m.id.userId = :userId
              and m.leftAt is null
              and g.deletedAt is null
            order by g.createdAt desc, g.id desc
            """)
    List<GroupResponse> findMyGroups(@Param("userId") Long userId);

    @Query("""
            select m from GroupMember m join ExpenseGroup g on g.id = m.id.groupId
            where m.id.groupId = :groupId
            and m.id.userId = :userId
            and m.leftAt is null
            and g.deletedAt is null
            """)
    Optional<GroupMember> findActiveMembership(@Param("groupId") Long groupId,
                                            @Param("userId") Long userId);

    @Query("""
            select new com.splitledger.split_ledger.group.GroupMemberResponse(
                u.id, u.name, u.email, m.role)
            from GroupMember m join User u on u.id = m.id.userId
            where m.id.groupId = :groupId and m.leftAt is null
            order by m.joinedAt, u.id
            """)
    List<GroupMemberResponse> findActiveMembers(@Param("groupId") Long groupId);

    @Query("""
            select m.id.userId from GroupMember m
            where m.id.groupId = :groupId and m.leftAt is null
            order by m.id.userId
            """)
    List<Long> findActiveUserIds(@Param("groupId") Long groupId);
}