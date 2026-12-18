package com.williamhsieh.financeapp.workspace.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.workspace.entity.WorkspaceMember;

public interface WorkspaceMemberRepository
    extends JpaRepository<WorkspaceMember, Long> {

        @Query("""
            SELECT m
            FROM WorkspaceMember m
            JOIN FETCH m.workspace w
            JOIN FETCH w.workspaceType
            JOIN FETCH m.workspaceMemberRole r
            WHERE m.user.id = :userId
            AND m.active = true
            AND m.deletedDate IS NULL
            AND w.active = true
            AND w.deletedDate IS NULL
            AND r.active = true
            AND r.deletedDate IS NULL
            ORDER BY w.name ASC, w.id ASC
            """)
        List<WorkspaceMember> findVisibleWorkspacesByUserId(
            @Param("userId") Long userId
        );

        @Query("""
            SELECT m
            FROM WorkspaceMember m
            JOIN FETCH m.workspace w
            JOIN FETCH w.workspaceType
            JOIN FETCH m.workspaceMemberRole r
            WHERE w.id = :workspaceId
            AND m.user.id = :userId
            AND m.active = true
            AND m.deletedDate IS NULL
            AND w.active = true
            AND w.deletedDate IS NULL
            AND r.active = true
            AND r.deletedDate IS NULL
            """)
        Optional<WorkspaceMember> findVisibleWorkspaceByIdAndUserId(
            @Param("workspaceId") Long workspaceId,
            @Param("userId") Long userId
        );

        @Query(value = """
            SELECT COUNT(*)
            FROM workspace_members m
            JOIN workspaces w
                ON w.id = m.workspace_id
            JOIN workspace_member_roles r
                ON r.id = m.workspace_member_role_id
            JOIN workspace_member_role_permissions rp
                ON rp.workspace_member_role_id = r.id
            JOIN workspace_permissions p
                ON p.id = rp.workspace_permission_id
            WHERE m.workspace_id = :workspaceId
            AND m.user_id = :userId
            AND p.code = :permissionCode
            AND w.is_active = TRUE AND w.deleted_date IS NULL
            AND m.is_active = TRUE AND m.deleted_date IS NULL
            AND r.is_active = TRUE AND r.deleted_date IS NULL
            AND rp.is_active = TRUE AND rp.deleted_date IS NULL
            AND p.is_active = TRUE AND p.deleted_date IS NULL
            """, nativeQuery = true)
        long countEffectivePermissions(
            @Param("workspaceId") Long workspaceId,
            @Param("userId") Long userId,
            @Param("permissionCode") String permissionCode
        );
}
