package com.williamhsieh.financeapp.finance.account.repository;

import java.util.Optional;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplate;

public interface ChartOfAccountTemplateRepository
    extends JpaRepository<ChartOfAccountTemplate, Long> {

    Optional<ChartOfAccountTemplate>
        findByCodeAndActiveTrueAndDeletedDateIsNull(
            String code
        );

    List<ChartOfAccountTemplate>
        findAllByDeletedDateIsNullOrderByCodeAsc();

    Optional<ChartOfAccountTemplate> findByIdAndDeletedDateIsNull(
        Long id
    );

    boolean existsByCode(String code);
}
