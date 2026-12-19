package com.williamhsieh.financeapp.finance.account.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record UpdateChartOfAccountRequest(

    @NotNull(message = "會計科目類別不可為空")
    @Positive(message = "會計科目類別 ID 必須大於 0")
    Long accountClassId,

    @NotBlank(message = "會計科目代碼不可為空")
    @Size(max = 50, message = "會計科目代碼不可超過 50 個字元")
    @Pattern(
        regexp = "^[A-Za-z0-9_]+$",
        message = "會計科目代碼僅能包含英文字母、數字及底線"
    )
    String code,

    @NotBlank(message = "會計科目名稱不可為空")
    @Size(max = 100, message = "會計科目名稱不可超過 100 個字元")
    String name,

    @Size(max = 255, message = "會計科目備註不可超過 255 個字元")
    String note

) {
}
