package com.williamhsieh.financeapp.finance.ledger.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.williamhsieh.financeapp.finance.ledger.entity.Ledger;

public interface LedgerRepository
    extends JpaRepository<Ledger, Long> {

    boolean existsByWorkspace_IdAndLedgerType_IdAndNameIgnoreCase(
        Long workspaceId,
        Long ledgerTypeId,
        String name
    );

    @EntityGraph(attributePaths = {"ledgerType", "baseCurrency"})
    List<Ledger>
        findAllByWorkspace_IdAndArchivedFalseAndDeletedDateIsNullOrderByCreatedDateDescIdDesc(
            Long workspaceId
        );

    @EntityGraph(attributePaths = {"ledgerType", "baseCurrency"})
    Optional<Ledger> findByIdAndWorkspace_IdAndArchivedFalseAndDeletedDateIsNull(
        Long ledgerId,
        Long workspaceId
    );

    boolean existsByWorkspace_IdAndLedgerType_IdAndNameIgnoreCaseAndIdNot(
        Long workspaceId,
        Long ledgerTypeId,
        String name,
        Long ledgerId
    );

    Optional<Ledger> findByIdAndWorkspace_IdAndDeletedDateIsNull(
        Long ledgerId,
        Long workspaceId
    );

    @EntityGraph(attributePaths = {"ledgerType", "baseCurrency"})
    List<Ledger>
        findAllByWorkspace_IdAndArchivedTrueAndDeletedDateIsNullOrderByArchivedDateDescIdDesc(
            Long workspaceId
        );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT l FROM Ledger l
        WHERE l.id = :ledgerId
        AND l.workspace.id = :workspaceId
        AND l.archived = false
        AND l.deletedDate IS NULL
        """)
    Optional<Ledger> findUnarchivedLedgerForUpdate(
        @Param("workspaceId") Long workspaceId,
        @Param("ledgerId") Long ledgerId
    );
}
