package com.williamhsieh.financeapp.finance.account.dto.response;

import java.time.LocalDateTime;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplate;

public record ChartOfAccountTemplateResponse(

    Long id,
    String code,
    String name,
    String note,
    boolean active,

    LocalDateTime createdDate,
    LocalDateTime updatedDate

) {

    public static ChartOfAccountTemplateResponse from(
        ChartOfAccountTemplate chartOfAccountTemplate
    ) {
        return new ChartOfAccountTemplateResponse(
            chartOfAccountTemplate.getId(),
            chartOfAccountTemplate.getCode(),
            chartOfAccountTemplate.getName(),
            chartOfAccountTemplate.getNote(),
            chartOfAccountTemplate.isActive(),
            chartOfAccountTemplate.getCreatedDate(),
            chartOfAccountTemplate.getUpdatedDate()
        );
    }
}
