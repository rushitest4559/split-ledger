package com.splitledger.split_ledger.expense;

import com.splitledger.split_ledger.audit.AuditAction;
import com.splitledger.split_ledger.audit.AuditService;
import com.splitledger.split_ledger.common.ApiException;
import com.splitledger.split_ledger.group.GroupMemberRepository;
import com.splitledger.split_ledger.user.UserRepository;
import com.splitledger.split_ledger.user.UserStatus;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;

@Service
public class ExpenseService {

    private final ExpenseRepository expenses;
    private final ExpenseSplitRepository splits;
    private final GroupMemberRepository members;
    private final UserRepository users;
    private final AuditService auditService;

    public ExpenseService(ExpenseRepository expenses, ExpenseSplitRepository splits,
                          GroupMemberRepository members, UserRepository users,
                          AuditService auditService) {
        this.expenses = expenses;
        this.splits = splits;
        this.members = members;
        this.users = users;
        this.auditService = auditService;
    }

    @Transactional
    public ExpenseResponse add(Long userId, Long groupId, CreateExpenseRequest request) {
        users.findById(userId)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED,
                        "User not found or disabled"));
        members.findActiveMembership(groupId, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                        "You do not have access to this group"));

        List<Long> activeIds = members.findActiveUserIds(groupId);
        Long paidBy = request.paidBy() == null ? userId : request.paidBy();
        List<Long> participants = request.participantIds() == null ? activeIds
                : request.participantIds().stream().distinct().sorted().toList();

        if (!activeIds.contains(paidBy) || !activeIds.containsAll(participants)) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Payer and participants must be active members");
        }

        long amount = request.amountPaise().longValueExact();
        LocalDate date = request.expenseDate() == null
                ? LocalDate.now(ZoneId.of("Asia/Kolkata")) : request.expenseDate();

        Expense expense = expenses.save(new Expense(groupId, paidBy, amount,
                request.description().trim(), date, userId));

        long base = amount / participants.size();
        long extra = amount % participants.size();
        List<ExpenseResponse.Share> shares = new ArrayList<>();
        for (int i = 0; i < participants.size(); i++) {
            long share = base + (i < extra ? 1 : 0);
            splits.save(new ExpenseSplit(expense.getId(), participants.get(i), share));
            shares.add(new ExpenseResponse.Share(participants.get(i), share));
        }

        auditService.log(userId, groupId, AuditAction.EXPENSE_ADDED,
                "EXPENSE", expense.getId(), null,
                Map.of("paidBy", paidBy, "amountPaise", amount, "splits", shares));

        return new ExpenseResponse(expense.getId(), paidBy, amount,
                request.description().trim(), date, userId, shares);
    }
}