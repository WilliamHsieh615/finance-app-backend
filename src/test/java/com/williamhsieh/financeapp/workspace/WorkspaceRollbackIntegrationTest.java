package com.williamhsieh.financeapp.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.williamhsieh.financeapp.support.IntegrationTestSupport;
import com.williamhsieh.financeapp.workspace.dto.request.CreateWorkspaceRequest;
import com.williamhsieh.financeapp.workspace.entity.WorkspaceMember;
import com.williamhsieh.financeapp.workspace.repository.WorkspaceMemberRepository;
import com.williamhsieh.financeapp.workspace.service.WorkspaceService;

class WorkspaceRollbackIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private WorkspaceService workspaceService;

    @MockitoSpyBean
    private WorkspaceMemberRepository workspaceMemberRepository;

    @Test
    void rollsBackWorkspaceWhenOwnerCannotBeSaved() {

        insertWorkspaceCreatePermission();
        
        String suffix = UUID.randomUUID().toString();
        String typeCode = "TEST_" + suffix.toUpperCase(java.util.Locale.ROOT);
        String name = "Rollback test " + suffix;

        jdbcTemplate.update("""
            INSERT INTO workspace_types (code, name, is_active)
            VALUES (?, '測試工作區類型', TRUE)
            """, typeCode);

        // 若測試環境已預載 OWNER，沿用現有資料。
        int insertedOwnerRole = jdbcTemplate.update("""
            INSERT INTO workspace_member_roles (code, name, is_active)
            SELECT 'OWNER', '工作區擁有者', TRUE
            WHERE NOT EXISTS (
                SELECT 1 FROM workspace_member_roles WHERE code = 'OWNER'
            )
            """);

        try {
            Long userId = jdbcTemplate.queryForObject("""
                SELECT id FROM users WHERE email = ?
                """, Long.class, "test@example.com");

            doThrow(new DataIntegrityViolationException("模擬 OWNER 儲存失敗"))
                .when(workspaceMemberRepository)
                .save(any(WorkspaceMember.class));

            var request = new CreateWorkspaceRequest(typeCode, name, null);

            assertThatThrownBy(() -> workspaceService.createWorkspace(userId, request))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("模擬 OWNER 儲存失敗");

            Long remaining = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM workspaces WHERE name = ?
                """, Long.class, name);

            assertThat(remaining).isZero();
        } finally {
            // 若回滾測試失敗，也清掉該案例留下的工作區。
            jdbcTemplate.update("DELETE FROM workspaces WHERE name = ?", name);
            jdbcTemplate.update("DELETE FROM workspace_types WHERE code = ?", typeCode);

            if (insertedOwnerRole == 1) {
                jdbcTemplate.update(
                    "DELETE FROM workspace_member_roles WHERE code = 'OWNER'"
                );
            }
        }
    }
}