package com.williamhsieh.financeapp.workspace.entity;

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
    name = "workspace_member_role_permissions",
    uniqueConstraints = @UniqueConstraint(
        columnNames = {"workspace_member_role_id", "workspace_permission_id"}
    ),
    indexes = @Index(
        name = "idx_wmrp_permission",
        columnList = "workspace_permission_id"
    )
)
public class WorkspaceMemberRolePermission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_member_role_id", nullable = false)
    private WorkspaceMemberRole workspaceMemberRole;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "workspace_permission_id", nullable = false)
    private WorkspacePermission workspacePermission;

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

    protected WorkspaceMemberRolePermission() {
    }

    public Long getId() {
        return id;
    }

    public WorkspaceMemberRole getWorkspaceMemberRole() {
        return workspaceMemberRole;
    }

    public WorkspacePermission getWorkspacePermission() {
        return workspacePermission;
    }

    public boolean isActive() {
        return active;
    }
}
