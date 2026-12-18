package com.williamhsieh.financeapp.finance.account.dto.response;

import java.time.LocalDateTime;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccount;

public record ChartOfAccountResponse(
    Long id,
    Long workspaceId,

    Long accountClassId,
    String accountClassCode,
    String accountClassName,
    String normalBalanceCode,

    String code,
    String name,
    String note,

    boolean system,
    boolean active,

    LocalDateTime createdDate,
    LocalDateTime updatedDate
) {

    public static ChartOfAccountResponse from(
        ChartOfAccount chartOfAccount
    ) {
        return new ChartOfAccountResponse(
            chartOfAccount.getId(),
            chartOfAccount.getWorkspace().getId(),

            chartOfAccount.getAccountClass().getId(),
            chartOfAccount.getAccountClass().getCode(),
            chartOfAccount.getAccountClass().getName(),
            chartOfAccount.getAccountClass()
                .getNormalBalanceType().getCode(),

            chartOfAccount.getCode(),
            chartOfAccount.getName(),
            chartOfAccount.getNote(),

            chartOfAccount.isSystem(),
            chartOfAccount.isActive(),

            chartOfAccount.getCreatedDate(),
            chartOfAccount.getUpdatedDate()
        );
    }
}
