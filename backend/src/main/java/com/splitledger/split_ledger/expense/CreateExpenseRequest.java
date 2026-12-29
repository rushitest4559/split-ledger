package com.splitledger.split_ledger.expense;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record CreateExpenseRequest(
        @NotBlank @Size(max = 255) String description,
        @NotNull @Positive @Digits(integer = 9, fraction = 0) BigDecimal amountPaise,
        Long paidBy,
        LocalDate expenseDate,
        @Size(min = 1) List<@NotNull Long> participantIds) {}