package com.williamhsieh.financeapp.finance.account.dto.response;

import com.williamhsieh.financeapp.finance.account.entity.Account;
import com.williamhsieh.financeapp.reference.currency.dto.response.CurrencySummaryResponse;

public record AccountResponse(
    Long id,
    Long ledgerId,
    AccountTypeOptionResponse accountType,
    CurrencySummaryResponse currency,
    String name,
    String legalName,
    String note,
    boolean active
) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(
            account.getId(),
            account.getLedger().getId(),
            AccountTypeOptionResponse.from(account.getAccountType()),
            CurrencySummaryResponse.from(account.getCurrency()),
            account.getName(),
            account.getLegalName(),
            account.getNote(),
            account.isActive()
        );
    }
}
