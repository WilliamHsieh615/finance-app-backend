package com.williamhsieh.financeapp.finance.account.dto.request;

import jakarta.validation.constraints.NotNull;

public record UpdateChartOfAccountStatusRequest(

    @NotNull(message = "會計科目啟用狀態不可為空")
    Boolean active

) {
}
