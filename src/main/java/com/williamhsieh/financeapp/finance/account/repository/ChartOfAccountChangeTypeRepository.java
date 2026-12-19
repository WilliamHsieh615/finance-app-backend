package com.williamhsieh.financeapp.finance.account.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountChangeType;

public interface ChartOfAccountChangeTypeRepository
    extends JpaRepository<ChartOfAccountChangeType, Long> {

    Optional<ChartOfAccountChangeType>
        findByCodeAndActiveTrueAndDeletedDateIsNull(
            String code
        );
}
