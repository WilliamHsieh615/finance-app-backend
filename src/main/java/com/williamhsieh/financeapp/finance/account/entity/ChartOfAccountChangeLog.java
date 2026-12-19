package com.williamhsieh.financeapp.finance.account.entity;

import java.time.LocalDateTime;
import java.util.Objects;

import org.hibernate.annotations.ColumnDefault;

import com.williamhsieh.financeapp.identity.user.entity.User;
import com.williamhsieh.financeapp.finance.account.model.ChartOfAccountSnapshot;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "chart_of_account_change_logs")
public class ChartOfAccountChangeLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "chart_of_account_id", nullable = false)
    private ChartOfAccount chartOfAccount;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "chart_of_account_change_type_id",
        nullable = false
    )
    private ChartOfAccountChangeType chartOfAccountChangeType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by_user_id")
    private User changedByUser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "previous_account_class_id")
    private AccountClass previousAccountClass;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "new_account_class_id")
    private AccountClass newAccountClass;

    @Column(name = "previous_code", length = 50)
    private String previousCode;

    @Column(name = "new_code", length = 50)
    private String newCode;

    @Column(name = "previous_name", length = 100)
    private String previousName;

    @Column(name = "new_name", length = 100)
    private String newName;

    @Column(name = "previous_note", length = 255)
    private String previousNote;

    @Column(name = "new_note", length = 255)
    private String newNote;

    @Column(name = "previous_is_active")
    private Boolean previousActive;

    @Column(name = "new_is_active")
    private Boolean newActive;

    @Column(name = "previous_deleted_date")
    private LocalDateTime previousDeletedDate;

    @Column(name = "new_deleted_date")
    private LocalDateTime newDeletedDate;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(
        name = "changed_date",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime changedDate;

    protected ChartOfAccountChangeLog() {
    }

    public ChartOfAccountChangeLog(
        ChartOfAccount chartOfAccount,
        ChartOfAccountChangeType chartOfAccountChangeType,
        User changedByUser,
        AccountClass previousAccountClass,
        AccountClass newAccountClass,
        ChartOfAccountSnapshot previousSnapshot,
        ChartOfAccountSnapshot newSnapshot
    ) {
        this.chartOfAccount = Objects.requireNonNull(
            chartOfAccount, "會計科目不可為空"
        );

        this.chartOfAccountChangeType = Objects.requireNonNull(
            chartOfAccountChangeType, "異動類型不可為空"
        );

        this.changedByUser = changedByUser;

        this.previousAccountClass = previousAccountClass;
        this.newAccountClass = newAccountClass;

        if (previousSnapshot != null) {
            this.previousCode = previousSnapshot.code();
            this.previousName = previousSnapshot.name();
            this.previousNote = previousSnapshot.note();
            this.previousActive = previousSnapshot.active();
            this.previousDeletedDate = previousSnapshot.deletedDate();
        }

        if (newSnapshot != null) {
            this.newCode = newSnapshot.code();
            this.newName = newSnapshot.name();
            this.newNote = newSnapshot.note();
            this.newActive = newSnapshot.active();
            this.newDeletedDate = newSnapshot.deletedDate();
        }
    }

    public Long getId() {
        return id;
    }

    public ChartOfAccount getChartOfAccount() {
        return chartOfAccount;
    }

    public ChartOfAccountChangeType getChartOfAccountChangeType() {
        return chartOfAccountChangeType;
    }

    public User getChangedByUser() {
        return changedByUser;
    }

    public AccountClass getPreviousAccountClass() {
        return previousAccountClass;
    }

    public AccountClass getNewAccountClass() {
        return newAccountClass;
    }

    public String getPreviousCode() {
        return previousCode;
    }

    public String getNewCode() {
        return newCode;
    }

    public String getPreviousName() {
        return previousName;
    }

    public String getNewName() {
        return newName;
    }

    public String getPreviousNote() {
        return previousNote;
    }

    public String getNewNote() {
        return newNote;
    }

    public Boolean getPreviousActive() {
        return previousActive;
    }

    public Boolean getNewActive() {
        return newActive;
    }

    public LocalDateTime getPreviousDeletedDate() {
        return previousDeletedDate;
    }

    public LocalDateTime getNewDeletedDate() {
        return newDeletedDate;
    }

    public LocalDateTime getChangedDate() {
        return changedDate;
    }
}
