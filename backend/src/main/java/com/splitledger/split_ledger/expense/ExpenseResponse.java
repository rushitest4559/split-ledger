package com.splitledger.split_ledger.expense;

import java.time.LocalDate;
import java.util.List;

public record ExpenseResponse(Long id, Long paidBy, Long amountPaise, String description,
                              LocalDate expenseDate, Long createdBy, List<Share> splits) {

    public record Share(Long userId, Long sharePaise) {}
}