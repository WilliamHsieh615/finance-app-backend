package com.williamhsieh.financeapp.finance.account.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.account.entity.AccountType;

public interface AccountTypeRepository extends JpaRepository<AccountType, Long> {

    List<AccountType>
        findAllByLedgerType_IdAndActiveTrueAndDeletedDateIsNullOrderByCodeAsc(
            Long ledgerTypeId
        );

    Optional<AccountType> findByIdAndLedgerType_IdAndActiveTrueAndDeletedDateIsNull(
        Long accountTypeId,
        Long ledgerTypeId
    );

    Optional<AccountType> findByLedgerType_IdAndCodeAndActiveTrueAndDeletedDateIsNull(
        Long ledgerTypeId,
        String code
    );
}
