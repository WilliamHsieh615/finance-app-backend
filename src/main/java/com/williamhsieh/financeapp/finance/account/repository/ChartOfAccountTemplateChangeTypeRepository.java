package com.williamhsieh.financeapp.finance.account.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplateChangeType;

public interface ChartOfAccountTemplateChangeTypeRepository
    extends JpaRepository<ChartOfAccountTemplateChangeType, Long> {

    Optional<ChartOfAccountTemplateChangeType>
        findByCodeAndActiveTrueAndDeletedDateIsNull(
            String code
        );
}
