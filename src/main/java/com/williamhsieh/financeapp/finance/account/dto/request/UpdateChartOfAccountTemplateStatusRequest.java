package com.williamhsieh.financeapp.finance.account.dto.request;

import jakarta.validation.constraints.NotNull;

public record UpdateChartOfAccountTemplateStatusRequest(

    @NotNull(message = "會計科目範本啟用狀態不可為空")
    Boolean active

) {
}
