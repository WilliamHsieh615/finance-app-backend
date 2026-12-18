package com.williamhsieh.financeapp.finance.account.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record CreateAccountRequest(
    @NotNull(message = "帳戶類型不可為空")
    @Positive(message = "帳戶類型 ID 必須大於 0")
    Long accountTypeId,

    @NotNull(message = "帳戶幣別不可為空")
    @Positive(message = "帳戶幣別 ID 必須大於 0")
    Long currencyId,

    @NotBlank(message = "帳戶名稱不可為空")
    @Size(max = 100, message = "帳戶名稱不可超過 100 個字元")
    String name,

    @Size(max = 150, message = "帳戶正式名稱不可超過 150 個字元")
    String legalName,

    @Size(max = 255, message = "帳戶備註不可超過 255 個字元")
    String note
) {}
