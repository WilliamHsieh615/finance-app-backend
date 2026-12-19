package com.williamhsieh.financeapp.finance.account.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateChartOfAccountTemplateRequest(

    @NotBlank(message = "會計科目範本名稱不可為空")
    @Size(max = 100, message = "會計科目範本名稱不可超過 100 個字元")
    String name,

    @Size(max = 255, message = "會計科目範本備註不可超過 255 個字元")
    String note

) {
}
