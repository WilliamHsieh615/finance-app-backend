package com.williamhsieh.financeapp.finance.account.entity;

import java.time.LocalDateTime;
import java.util.Objects;

import org.hibernate.annotations.ColumnDefault;

import com.williamhsieh.financeapp.workspace.entity.Workspace;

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
@Table(name = "chart_of_accounts")
public class ChartOfAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "account_class_id", nullable = false)
    private AccountClass accountClass;

    @Column(nullable = false, length = 50)
    private String code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 255)
    private String note;

    @ColumnDefault("FALSE")
    @Column(name = "is_system", nullable = false)
    private boolean system;

    @ColumnDefault("TRUE")
    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(
        name = "created_date",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime createdDate;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(
        name = "updated_date",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime updatedDate;

    @Column(name = "deleted_date")
    private LocalDateTime deletedDate;

    protected ChartOfAccount() {
    }

    public ChartOfAccount(
        Workspace workspace,
        AccountClass accountClass,
        String code,
        String name,
        String note,
        boolean system
    ) {
        this.workspace = Objects.requireNonNull(
            workspace, "工作區不可為空"
        );
        this.accountClass = Objects.requireNonNull(
            accountClass, "會計科目類別不可為空"
        );
        this.code = Objects.requireNonNull(
            code, "會計科目代碼不可為空"
        );
        this.name = Objects.requireNonNull(
            name, "會計科目名稱不可為空"
        );
        this.note = note;
        this.system = system;
        this.active = true;
    }

    public Long getId() {
        return id;
    }

    public Workspace getWorkspace() {
        return workspace;
    }

    public AccountClass getAccountClass() {
        return accountClass;
    }

    public String getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getNote() {
        return note;
    }

    public boolean isSystem() {
        return system;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getCreatedDate() {
        return createdDate;
    }

    public LocalDateTime getUpdatedDate() {
        return updatedDate;
    }

    public LocalDateTime getDeletedDate() {
        return deletedDate;
    }

    public void setCode(String code) {
        this.code = Objects.requireNonNull(
            code, "會計科目代碼不可為空"
        );
    }

    public void setName(String name) {
        this.name = Objects.requireNonNull(
            name, "會計科目名稱不可為空"
        );
    }

    public void setNote(String note) {
        this.note = note;
    }

    public void setAccountClass(AccountClass accountClass) {
        this.accountClass = Objects.requireNonNull(
            accountClass, "會計科目類別不可為空"
        );
    }

    public boolean isAvailable() {
        return active && deletedDate == null;
    }

    public void deactivate() {
        if (system) {
            throw new IllegalStateException("系統預設科目不可停用");
        }

        this.active = false;
    }

    public void activate() {
        if (this.deletedDate != null) {
            throw new IllegalStateException("已刪除的科目不可啟用");
        }

        this.active = true;
    }

    public void softDelete(LocalDateTime deletedDate) {
        if (this.deletedDate != null) {
            return;
        }

        if (system) {
            throw new IllegalStateException("系統預設科目不可刪除");
        }

        this.deletedDate = Objects.requireNonNull(
            deletedDate, "刪除時間不可為空"
        );

        this.active = false;
    }
}
