package com.williamhsieh.financeapp.finance.account.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.williamhsieh.financeapp.finance.account.entity.Account;

import jakarta.persistence.LockModeType;

public interface AccountRepository extends JpaRepository<Account, Long> {

    boolean existsByLedger_Id(Long ledgerId);

    boolean existsByLedger_IdAndNameIgnoreCase(Long ledgerId, String name);

    @EntityGraph(attributePaths = {"accountType", "currency"})
    List<Account> findAllByLedger_IdAndDeletedDateIsNullOrderByNameAscIdAsc(
        Long ledgerId
    );

    @EntityGraph(attributePaths = {"accountType", "currency"})
    Optional<Account> findByIdAndLedger_IdAndDeletedDateIsNull(
        Long accountId,
        Long ledgerId
    );

    boolean existsByLedger_IdAndNameIgnoreCaseAndIdNot(
        Long ledgerId,
        String name,
        Long accountId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<Account> findAllByLedger_IdAndAccountType_IdAndCurrency_Id(
        Long ledgerId,
        Long accountTypeId,
        Long currencyId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT a FROM Account a
        WHERE a.id = :accountId
        AND a.ledger.id = :ledgerId
        AND a.deletedDate IS NULL
        """)
    Optional<Account> findByIdAndLedgerIdForUpdate(
        @Param("accountId") Long accountId,
        @Param("ledgerId") Long ledgerId
    );

    boolean existsByChartOfAccount_Id(
        Long chartOfAccountId
    );

    boolean existsByChartOfAccount_IdAndActiveTrueAndDeletedDateIsNull(
        Long chartOfAccountId
    );
}
