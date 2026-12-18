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
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
    name = "workspace_members",
    uniqueConstraints = @UniqueConstraint(
        columnNames = {"workspace_id", "user_id"}
    )
)
public class WorkspaceMember {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_id", nullable = false)
    private Workspace workspace;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_member_role_id", nullable = false)
    private WorkspaceMemberRole workspaceMemberRole;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @ColumnDefault("CURRENT_TIMESTAMP")
    @Column(name = "joined_date", nullable = false, insertable = false)
    private LocalDateTime joinedDate;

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

    protected WorkspaceMember() {
    }

    public WorkspaceMember(
        Workspace workspace,
        User user,
        WorkspaceMemberRole workspaceMemberRole
    ) {
        this.workspace = workspace;
        this.user = user;
        this.workspaceMemberRole = workspaceMemberRole;
    }

    public Long getId() {
        return id;
    }

    public Workspace getWorkspace() {
        return workspace;
    }

    public User getUser() {
        return user;
    }

    public WorkspaceMemberRole getWorkspaceMemberRole() {
        return workspaceMemberRole;
    }

    public boolean isActive() {
        return active;
    }

    public LocalDateTime getJoinedDate() {
        return joinedDate;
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
