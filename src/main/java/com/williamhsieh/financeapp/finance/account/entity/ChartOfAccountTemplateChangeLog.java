package com.williamhsieh.financeapp.finance.account.entity;

import java.time.LocalDateTime;
import java.util.Objects;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import com.williamhsieh.financeapp.finance.account.model.ChartOfAccountTemplateSnapshot;
import com.williamhsieh.financeapp.identity.user.entity.User;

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
@Table(name = "chart_of_account_template_change_logs")
public class ChartOfAccountTemplateChangeLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "chart_of_account_template_id",
        nullable = false
    )
    private ChartOfAccountTemplate chartOfAccountTemplate;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
        name = "chart_of_account_template_change_type_id",
        nullable = false
    )
    private ChartOfAccountTemplateChangeType
        chartOfAccountTemplateChangeType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "changed_by_user_id")
    private User changedByUser;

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

    @Generated(event = EventType.INSERT)
    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(
        name = "changed_date",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime changedDate;

    protected ChartOfAccountTemplateChangeLog() {
    }

    public ChartOfAccountTemplateChangeLog(
        ChartOfAccountTemplate chartOfAccountTemplate,
        ChartOfAccountTemplateChangeType chartOfAccountTemplateChangeType,
        User changedByUser,
        ChartOfAccountTemplateSnapshot previousSnapshot,
        ChartOfAccountTemplateSnapshot newSnapshot
    ) {
        this.chartOfAccountTemplate = Objects.requireNonNull(
            chartOfAccountTemplate,
            "會計科目範本不可為空"
        );

        this.chartOfAccountTemplateChangeType = Objects.requireNonNull(
            chartOfAccountTemplateChangeType,
            "異動類型不可為空"
        );

        this.changedByUser = changedByUser;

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

    public ChartOfAccountTemplate getChartOfAccountTemplate() {
        return chartOfAccountTemplate;
    }

    public ChartOfAccountTemplateChangeType getChartOfAccountTemplateChangeType() {
        return chartOfAccountTemplateChangeType;
    }

    public User getChangedByUser() {
        return changedByUser;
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
