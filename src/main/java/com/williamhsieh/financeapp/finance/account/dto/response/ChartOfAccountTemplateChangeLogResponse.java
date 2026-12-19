package com.williamhsieh.financeapp.finance.account.dto.response;

import java.time.LocalDateTime;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplateChangeLog;

public record ChartOfAccountTemplateChangeLogResponse(

    Long id,
    Long chartOfAccountTemplateId,

    String changeTypeCode,
    String changeTypeName,

    Long changedByUserId,
    String changedByUserName,

    ChartOfAccountTemplateChangeSnapshotResponse previous,
    ChartOfAccountTemplateChangeSnapshotResponse current,

    LocalDateTime changedDate

) {

    public static ChartOfAccountTemplateChangeLogResponse from(
        ChartOfAccountTemplateChangeLog chartOfAccountTemplateChangeLog
    ) {
        var changedByUser =
            chartOfAccountTemplateChangeLog.getChangedByUser();

        ChartOfAccountTemplateChangeSnapshotResponse previous =
            chartOfAccountTemplateChangeLog.getPreviousCode() == null
                ? null
                : new ChartOfAccountTemplateChangeSnapshotResponse(
                    chartOfAccountTemplateChangeLog.getPreviousCode(),
                    chartOfAccountTemplateChangeLog.getPreviousName(),
                    chartOfAccountTemplateChangeLog.getPreviousNote(),
                    chartOfAccountTemplateChangeLog.getPreviousActive(),
                    chartOfAccountTemplateChangeLog.getPreviousDeletedDate()
                );

        ChartOfAccountTemplateChangeSnapshotResponse current =
            chartOfAccountTemplateChangeLog.getNewCode() == null
                ? null
                : new ChartOfAccountTemplateChangeSnapshotResponse(
                    chartOfAccountTemplateChangeLog.getNewCode(),
                    chartOfAccountTemplateChangeLog.getNewName(),
                    chartOfAccountTemplateChangeLog.getNewNote(),
                    chartOfAccountTemplateChangeLog.getNewActive(),
                    chartOfAccountTemplateChangeLog.getNewDeletedDate()
                );

        return new ChartOfAccountTemplateChangeLogResponse(
            chartOfAccountTemplateChangeLog.getId(),
            chartOfAccountTemplateChangeLog
                .getChartOfAccountTemplate().getId(),

            chartOfAccountTemplateChangeLog
                .getChartOfAccountTemplateChangeType().getCode(),
            chartOfAccountTemplateChangeLog
                .getChartOfAccountTemplateChangeType().getName(),

            changedByUser == null
                ? null : changedByUser.getId(),

            changedByUser == null
                ? null : changedByUser.getName(),

            previous,
            current,

            chartOfAccountTemplateChangeLog.getChangedDate()
        );
    }
}
