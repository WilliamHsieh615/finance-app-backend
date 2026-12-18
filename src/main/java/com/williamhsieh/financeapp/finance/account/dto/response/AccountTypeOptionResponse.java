package com.williamhsieh.financeapp.finance.account.dto.response;

import com.williamhsieh.financeapp.finance.account.entity.AccountType;

public record AccountTypeOptionResponse(
    Long id,
    String code,
    String name
) {

    public static AccountTypeOptionResponse from(AccountType accountType) {
        return new AccountTypeOptionResponse(
            accountType.getId(),
            accountType.getCode(),
            accountType.getName()
        );
    }
}
