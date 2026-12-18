package com.williamhsieh.financeapp.finance.account.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.ColumnDefault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "chart_of_account_template_items",
    uniqueConstraints = {
        @UniqueConstraint(
            columnNames = {
                "chart_of_account_template_id",
                "code"
            }
        )
    },
    indexes = {
        @Index(columnList = "account_class_id")
    }
)
public class ChartOfAccountTemplateItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(
        fetch = FetchType.LAZY,
        optional = false
    )
    @JoinColumn(
        name = "chart_of_account_template_id",
        nullable = false
    )
    private ChartOfAccountTemplate chartOfAccountTemplate;

    @ManyToOne(
        fetch = FetchType.LAZY,
        optional = false
    )
    @JoinColumn(
        name = "account_class_id",
        nullable = false
    )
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

    protected ChartOfAccountTemplateItem() {
    }

    public Long getId() {
        return id;
    }

    public ChartOfAccountTemplate getChartOfAccountTemplate() {
        return chartOfAccountTemplate;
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

    public boolean isAvailable() {
        return active && deletedDate == null;
    }
}
