package com.williamhsieh.financeapp.finance.account.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.williamhsieh.financeapp.finance.account.entity.AccountOpeningBalance;

public interface AccountOpeningBalanceRepository
    extends JpaRepository<AccountOpeningBalance, Long> {

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("""
            SELECT ob FROM AccountOpeningBalance ob
            WHERE ob.accountId = :accountId
            """)
        Optional<AccountOpeningBalance> findByAccountIdForUpdate(
            @Param("accountId") Long accountId
        );
}
