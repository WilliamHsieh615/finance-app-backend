package com.williamhsieh.financeapp.finance.account.dto.response;

import java.time.LocalDateTime;

public record ChartOfAccountChangeSnapshotResponse(
    Long accountClassId,
    String accountClassCode,
    String code,
    String name,
    String note,
    Boolean active,
    LocalDateTime deletedDate
) {
}
