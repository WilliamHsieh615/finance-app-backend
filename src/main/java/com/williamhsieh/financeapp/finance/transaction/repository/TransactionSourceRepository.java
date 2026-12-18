package com.williamhsieh.financeapp.finance.transaction.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.transaction.entity.TransactionSource;

public interface TransactionSourceRepository
    extends JpaRepository<TransactionSource, Long> {

    List<TransactionSource>
        findAllByTransactionSourceType_CodeAndTransactionSourceType_ActiveTrueAndTransactionSourceType_DeletedDateIsNullAndSourceTypeIsNullAndSourceIdIsNullAndActiveTrueAndDeletedDateIsNull(
            String code
        );
}
