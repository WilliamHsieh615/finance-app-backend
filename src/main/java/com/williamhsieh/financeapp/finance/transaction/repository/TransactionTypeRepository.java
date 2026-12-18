package com.williamhsieh.financeapp.finance.transaction.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.transaction.entity.TransactionType;

public interface TransactionTypeRepository
    extends JpaRepository<TransactionType, Long> {

    Optional<TransactionType>
        findByLedgerType_IdAndCodeAndActiveTrueAndDeletedDateIsNull(
            Long ledgerTypeId,
            String code
        );
}
