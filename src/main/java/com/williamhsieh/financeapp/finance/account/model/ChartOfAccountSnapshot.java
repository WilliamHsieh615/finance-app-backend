package com.williamhsieh.financeapp.finance.account.model;

import java.time.LocalDateTime;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccount;

public record ChartOfAccountSnapshot(

    Long accountClassId,
    String code,
    String name,
    String note,
    boolean active,
    LocalDateTime deletedDate

) {

    public static ChartOfAccountSnapshot from(
        ChartOfAccount chartOfAccount
    ) {
        return new ChartOfAccountSnapshot(
            chartOfAccount.getAccountClass().getId(),
            chartOfAccount.getCode(),
            chartOfAccount.getName(),
            chartOfAccount.getNote(),
            chartOfAccount.isActive(),
            chartOfAccount.getDeletedDate()
        );
    }
}
