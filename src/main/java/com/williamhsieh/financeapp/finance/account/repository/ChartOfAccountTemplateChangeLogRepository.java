package com.williamhsieh.financeapp.finance.account.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplateChangeLog;

public interface ChartOfAccountTemplateChangeLogRepository
    extends JpaRepository<ChartOfAccountTemplateChangeLog, Long> {

    @EntityGraph(attributePaths = {
        "chartOfAccountTemplate",
        "chartOfAccountTemplateChangeType",
        "changedByUser"
    })
    List<ChartOfAccountTemplateChangeLog>
        findAllByChartOfAccountTemplate_IdOrderByChangedDateDescIdDesc(
            Long templateId
        );
}
