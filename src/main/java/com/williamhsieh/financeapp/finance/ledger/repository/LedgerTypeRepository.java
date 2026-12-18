package com.williamhsieh.financeapp.finance.ledger.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.ledger.entity.LedgerType;

public interface LedgerTypeRepository
    extends JpaRepository<LedgerType, Long> {

    List<LedgerType>
        findAllByActiveTrueAndDeletedDateIsNullOrderByCodeAsc();

    Optional<LedgerType>
        findByCodeIgnoreCaseAndActiveTrueAndDeletedDateIsNull(
            String code
        );

    Optional<LedgerType>
        findByIdAndActiveTrueAndDeletedDateIsNull(
            Long id
        );
}
