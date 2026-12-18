package com.williamhsieh.financeapp.workspace.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.ColumnDefault;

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
@Table(name = "workspaces")
public class Workspace {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_type_id", nullable = false)
    private WorkspaceType workspaceType;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_user_id")
    private User createdByUser;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "note", length = 255)
    private String note;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "created_date", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime createdDate;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "updated_date", nullable = false,
            insertable = false, updatable = false)
    private LocalDateTime updatedDate;

    @Column(name = "deleted_date")
    private LocalDateTime deletedDate;

    protected Workspace() {
    }

    public Workspace(
        WorkspaceType workspaceType,
        User createdByUser,
        String name,
        String note
    ) {
        this.workspaceType = workspaceType;
        this.createdByUser = createdByUser;
        this.name = name;
        this.note = note;
    }

    public Long getId() {
        return id;
    }

    public WorkspaceType getWorkspaceType() {
        return workspaceType;
    }

    public User getCreatedByUser() {
        return createdByUser;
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
}
