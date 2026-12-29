package com.splitledger.split_ledger.expense;

import jakarta.persistence.*;

@Entity
@Table(name = "expense_splits")
public class ExpenseSplit {

    @EmbeddedId
    private ExpenseSplitId id;

    @Column(name = "share_paise", nullable = false)
    private Long sharePaise;

    protected ExpenseSplit() {}

    public ExpenseSplit(Long expenseId, Long userId, Long sharePaise) {
        this.id = new ExpenseSplitId(expenseId, userId);
        this.sharePaise = sharePaise;
    }
}