package com.williamhsieh.financeapp.finance.account.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateAccountRequest(
    @NotBlank(message = "帳戶名稱不可為空")
    @Size(max = 100, message = "帳戶名稱不可超過 100 個字元")
    String name,

    @Size(max = 150, message = "帳戶正式名稱不可超過 150 個字元")
    String legalName,

    @Size(max = 255, message = "帳戶備註不可超過 255 個字元")
    String note
) {}
