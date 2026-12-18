package com.williamhsieh.financeapp.finance.account.entity;

import java.time.LocalDateTime;

import com.williamhsieh.financeapp.finance.ledger.entity.LedgerType;
import com.williamhsieh.financeapp.resource.icon.entity.Icon;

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
    name = "account_types",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uk_account_types_ledger_type_code",
            columnNames = {
                "ledger_type_id",
                "code"
            }
        )
    },
    indexes = {
        @Index(
            name = "idx_account_types_account_class",
            columnList = "account_class_id"
        )
    }
)
public class AccountType {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(
        fetch = FetchType.LAZY,
        optional = false
    )
    @JoinColumn(
        name = "ledger_type_id",
        nullable = false
    )
    private LedgerType ledgerType;

    @ManyToOne(
        fetch = FetchType.LAZY,
        optional = false
    )
    @JoinColumn(
        name = "account_class_id",
        nullable = false
    )
    private AccountClass accountClass;

    @Column(
        name = "code",
        nullable = false,
        length = 50
    )
    private String code;

    @Column(
        name = "name",
        nullable = false,
        length = 100
    )
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "icon_id")
    private Icon icon;

    @Column(
        name = "is_contra",
        nullable = false
    )
    private boolean contra;

    @Column(
        name = "note",
        length = 255
    )
    private String note;

    @Column(
        name = "is_active",
        nullable = false
    )
    private boolean active = true;

    @Column(
        name = "created_date",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime createdDate;

    @Column(
        name = "updated_date",
        nullable = false,
        insertable = false,
        updatable = false
    )
    private LocalDateTime updatedDate;

    @Column(name = "deleted_date")
    private LocalDateTime deletedDate;

    protected AccountType() {
    }

    public Long getId() {
        return id;
    }

    public LedgerType getLedgerType() {
        return ledgerType;
    }

    public void setLedgerType(
        LedgerType ledgerType
    ) {
        this.ledgerType = ledgerType;
    }

    public AccountClass getAccountClass() {
        return accountClass;
    }

    public void setAccountClass(
        AccountClass accountClass
    ) {
        this.accountClass = accountClass;
    }

    public String getCode() {
        return code;
    }

    public void setCode(
        String code
    ) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(
        String name
    ) {
        this.name = name;
    }

    public Icon getIcon() {
        return icon;
    }

    public void setIcon(
        Icon icon
    ) {
        this.icon = icon;
    }

    public boolean isContra() {
        return contra;
    }

    public void setContra(
        boolean contra
    ) {
        this.contra = contra;
    }

    public String getNote() {
        return note;
    }

    public void setNote(
        String note
    ) {
        this.note = note;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(
        boolean active
    ) {
        this.active = active;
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

    public void setDeletedDate(
        LocalDateTime deletedDate
    ) {
        this.deletedDate = deletedDate;
    }

    public byte getEffectiveNetWorthDirection() {
        byte direction =
            accountClass.getNetWorthDirection();

        if (contra) {
            return (byte) (direction * -1);
        }

        return direction;
    }

    public boolean isUserCreatable() {
        return !"OPENING_BALANCE_EQUITY".equals(this.code);
    }
}