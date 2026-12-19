package com.williamhsieh.financeapp.finance.account.repository;

import java.util.Optional;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccount;

public interface ChartOfAccountRepository
    extends JpaRepository<ChartOfAccount, Long> {

    Optional<ChartOfAccount>
        findByWorkspace_IdAndCodeAndActiveTrueAndDeletedDateIsNull(
            Long workspaceId,
            String code
        );

    boolean existsByWorkspace_IdAndCode(
        Long workspaceId,
        String code
    );

    @EntityGraph(attributePaths = {
        "accountClass",
        "accountClass.normalBalanceType"
    })
    List<ChartOfAccount>
        findAllByWorkspace_IdAndDeletedDateIsNullOrderByCodeAsc(
            Long workspaceId
        );

    @EntityGraph(attributePaths = {
        "accountClass",
        "accountClass.normalBalanceType"
    })
    Optional<ChartOfAccount>
        findByIdAndWorkspace_IdAndDeletedDateIsNull(
            Long chartOfAccountId,
            Long workspaceId
        );

    boolean existsByWorkspace_IdAndCodeAndIdNot(
        Long workspaceId,
        String code,
        Long chartOfAccountId
    );

    boolean existsByIdAndWorkspace_Id(
        Long chartOfAccountId,
        Long workspaceId
    );
}
