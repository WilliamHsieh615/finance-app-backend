package com.williamhsieh.financeapp.finance.transaction.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.transaction.entity.TransactionStatus;

public interface TransactionStatusRepository
    extends JpaRepository<TransactionStatus, Long> {

    Optional<TransactionStatus> findByCodeAndActiveTrueAndDeletedDateIsNull(
        String code
    );
}
