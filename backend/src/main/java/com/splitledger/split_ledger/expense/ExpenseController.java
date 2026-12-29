package com.splitledger.split_ledger.expense;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/groups/{groupId}/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ExpenseResponse add(@AuthenticationPrincipal Long userId,
                               @PathVariable Long groupId,
                               @Valid @RequestBody CreateExpenseRequest request) {
        return expenseService.add(userId, groupId, request);
    }
}