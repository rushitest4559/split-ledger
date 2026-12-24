package com.splitledger.split_ledger.group;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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
}