package com.splitledger.split_ledger.group;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

import java.util.Locale;

public record AddMemberRequest(@NotBlank @Email String email) {

    // Runs before validation, so spaces and capitals are accepted
    public AddMemberRequest {
        if (email != null) {
            email = email.trim().toLowerCase(Locale.ROOT);
        }
    }
}