package com.williamhsieh.financeapp.finance.ledger.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateLedgerRequest(

    @NotNull(
        message = "帳本類型不可為空"
    )
    Long ledgerTypeId,

    @NotNull(
        message = "基準幣別不可為空"
    )
    Long baseCurrencyId,

    @NotBlank(
        message = "帳本名稱不可為空"
    )
    @Size(
        max = 100,
        message = "帳本名稱不可超過 100 個字元"
    )
    String name,

    @Size(
        max = 255,
        message = "帳本備註不可超過 255 個字元"
    )
    String note

) {
}
