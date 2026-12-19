package com.williamhsieh.financeapp.finance.account.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplateItem;

public interface ChartOfAccountTemplateItemRepository
    extends JpaRepository<ChartOfAccountTemplateItem, Long> {

    @EntityGraph(attributePaths = {
        "accountClass"
    })
    List<ChartOfAccountTemplateItem>
        findAllByChartOfAccountTemplate_IdAndActiveTrueAndDeletedDateIsNullOrderByIdAsc(
            Long chartOfAccountTemplateId
        );

    boolean existsByChartOfAccountTemplate_IdAndDeletedDateIsNull(
        Long templateId
    );
}
