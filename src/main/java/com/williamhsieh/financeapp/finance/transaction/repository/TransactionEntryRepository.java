package com.williamhsieh.financeapp.finance.transaction.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.finance.transaction.entity.TransactionEntry;

public interface TransactionEntryRepository
    extends JpaRepository<TransactionEntry, Long> {

    List<TransactionEntry>
        findAllByJournalEntry_IdAndDeletedDateIsNullOrderByLineNumberAsc(
            Long journalEntryId
        );

    boolean existsByJournalEntry_IdAndLineNumber(
        Long journalEntryId,
        int lineNumber
    );

    boolean existsByAccount_Id(Long accountId);

    boolean existsByAccount_IdAndJournalEntry_PostedDateIsNotNull(Long accountId);

    List<TransactionEntry> findAllByJournalEntry_IdAndAccount_IdAndDeletedDateIsNull(
        Long journalEntryId,
        Long accountId
    );

    boolean existsByChartOfAccount_Id(
        Long chartOfAccountId
    );
}
