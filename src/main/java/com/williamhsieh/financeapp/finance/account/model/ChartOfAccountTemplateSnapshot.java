package com.williamhsieh.financeapp.finance.account.model;

import java.time.LocalDateTime;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplate;

public record ChartOfAccountTemplateSnapshot(

    String code,
    String name,
    String note,
    boolean active,
    LocalDateTime deletedDate

) {

    public static ChartOfAccountTemplateSnapshot from(
        ChartOfAccountTemplate chartOfAccountTemplate
    ) {
        return new ChartOfAccountTemplateSnapshot(
            chartOfAccountTemplate.getCode(),
            chartOfAccountTemplate.getName(),
            chartOfAccountTemplate.getNote(),
            chartOfAccountTemplate.isActive(),
            chartOfAccountTemplate.getDeletedDate()
        );
    }
}
