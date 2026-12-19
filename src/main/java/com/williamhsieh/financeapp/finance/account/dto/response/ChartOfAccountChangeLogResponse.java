package com.williamhsieh.financeapp.finance.account.dto.response;

import java.time.LocalDateTime;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountChangeLog;

public record ChartOfAccountChangeLogResponse(
    Long id,
    Long chartOfAccountId,

    String changeTypeCode,
    String changeTypeName,

    Long changedByUserId,
    String changedByUserName,

    ChartOfAccountChangeSnapshotResponse previous,
    ChartOfAccountChangeSnapshotResponse current,

    LocalDateTime changedDate
) {

    public static ChartOfAccountChangeLogResponse from(
        ChartOfAccountChangeLog chartOfAccountChangeLog
    ) {
        var previousAccountClass =
            chartOfAccountChangeLog.getPreviousAccountClass();

        var newAccountClass =
            chartOfAccountChangeLog.getNewAccountClass();

        var changedByUser =
            chartOfAccountChangeLog.getChangedByUser();

        ChartOfAccountChangeSnapshotResponse previous =
            previousAccountClass == null
                ? null
                : new ChartOfAccountChangeSnapshotResponse(
                    previousAccountClass.getId(),
                    previousAccountClass.getCode(),
                    chartOfAccountChangeLog.getPreviousCode(),
                    chartOfAccountChangeLog.getPreviousName(),
                    chartOfAccountChangeLog.getPreviousNote(),
                    chartOfAccountChangeLog.getPreviousActive(),
                    chartOfAccountChangeLog.getPreviousDeletedDate()
                );

        ChartOfAccountChangeSnapshotResponse current =
            newAccountClass == null
                ? null
                : new ChartOfAccountChangeSnapshotResponse(
                    newAccountClass.getId(),
                    newAccountClass.getCode(),
                    chartOfAccountChangeLog.getNewCode(),
                    chartOfAccountChangeLog.getNewName(),
                    chartOfAccountChangeLog.getNewNote(),
                    chartOfAccountChangeLog.getNewActive(),
                    chartOfAccountChangeLog.getNewDeletedDate()
                );

        return new ChartOfAccountChangeLogResponse(
            chartOfAccountChangeLog.getId(),
            chartOfAccountChangeLog.getChartOfAccount().getId(),

            chartOfAccountChangeLog
                .getChartOfAccountChangeType().getCode(),
            chartOfAccountChangeLog
                .getChartOfAccountChangeType().getName(),

            changedByUser == null
                ? null : changedByUser.getId(),

            changedByUser == null
                ? null : changedByUser.getName(),

            previous,
            current,

            chartOfAccountChangeLog.getChangedDate()
        );
    }
}
