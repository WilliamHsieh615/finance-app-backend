package com.williamhsieh.financeapp.finance.account.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.ColumnDefault;

import com.williamhsieh.financeapp.finance.transaction.entity.JournalEntry;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapsId;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "account_opening_balances")
public class AccountOpeningBalance {

    @Id
    @Column(name = "account_id")
    private Long accountId;

    @MapsId
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "journal_entry_id", nullable = false, unique = true)
    private JournalEntry journalEntry;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "created_date", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime createdDate;

    protected AccountOpeningBalance() {
    }

    public AccountOpeningBalance(Account account, JournalEntry journalEntry) {
        this.account = account;
        this.journalEntry = journalEntry;
    }

    public Long getAccountId() {
        return accountId;
    }

    public Account getAccount() {
        return account;
    }

    public JournalEntry getJournalEntry() {
        return journalEntry;
    }

    public LocalDateTime getCreatedDate() {
        return createdDate;
    }
}
