package com.splitledger.split_ledger.expense;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record ExpenseSplitId(
        @Column(name = "expense_id") Long expenseId,
        @Column(name = "user_id") Long userId) {}