package com.williamhsieh.financeapp.finance.account.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountChangeLog;

public interface ChartOfAccountChangeLogRepository
    extends JpaRepository<ChartOfAccountChangeLog, Long> {

    @EntityGraph(attributePaths = {
        "chartOfAccount",
        "chartOfAccountChangeType",
        "changedByUser",
        "previousAccountClass",
        "newAccountClass"
    })
    List<ChartOfAccountChangeLog>
        findAllByChartOfAccount_IdAndChartOfAccount_Workspace_IdOrderByChangedDateDescIdDesc(
            Long chartOfAccountId,
            Long workspaceId
        );
}
