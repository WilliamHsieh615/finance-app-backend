package com.williamhsieh.financeapp.finance.account.entity;

import java.time.LocalDateTime;
import java.util.Objects;

import org.hibernate.annotations.ColumnDefault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "chart_of_account_templates")
public class ChartOfAccountTemplate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(
        nullable = false,
        unique = true,
        length = 50
    )
    private String code;

    @Column(
        nullable = false,
        length = 100
    )
    private String name;

    @Column(length = 255)
    private String note;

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

    protected ChartOfAccountTemplate() {
    }

    public ChartOfAccountTemplate(
        String code,
        String name,
        String note
    ) {
        this.code = code;
        this.name = name;
        this.note = note;
        this.active = true;
    }

    public void update(
        String name,
        String note
    ) {
        this.name = name;
        this.note = note;
    }

    public Long getId() {
        return id;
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

    public void deactivate() {
        this.active = false;
    }

    public void activate() {
        if (this.deletedDate != null) {
            throw new IllegalStateException(
                "已刪除的會計科目範本不可啟用"
            );
        }

        this.active = true;
    }

    public void softDelete(LocalDateTime deletedDate) {
        if (this.deletedDate != null) {
            return;
        }

        this.deletedDate = Objects.requireNonNull(
            deletedDate, "刪除時間不可為空"
        );

        this.active = false;
    }
}
