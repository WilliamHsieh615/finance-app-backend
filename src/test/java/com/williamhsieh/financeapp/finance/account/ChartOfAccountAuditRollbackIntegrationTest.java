package com.williamhsieh.financeapp.finance.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountRequest;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountChangeLog;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountChangeLogRepository;
import com.williamhsieh.financeapp.finance.account.service.ChartOfAccountService;
import com.williamhsieh.financeapp.support.IntegrationTestSupport;
import com.williamhsieh.financeapp.workspace.dto.request.CreateWorkspaceRequest;
import com.williamhsieh.financeapp.workspace.service.WorkspaceService;

@TestPropertySource(properties = """
    spring.datasource.url=jdbc:h2:mem:chart_of_account_audit_rollback;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1
    """)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ChartOfAccountAuditRollbackIntegrationTest
    extends IntegrationTestSupport {

    @Autowired
    private WorkspaceService workspaceService;

    @Autowired
    private ChartOfAccountService chartOfAccountService;

    @MockitoSpyBean
    private ChartOfAccountChangeLogRepository
        chartOfAccountChangeLogRepository;

    @Test
    void rollsBackChartOfAccountUpdateWhenAuditSaveFails() {

        insertWorkspaceCreatePermission();
        insertAccountClassDefinitions();
        insertChartOfAccountTemplateDefinitions();
        insertChartOfAccountChangeTypeDefinitions();

        jdbcTemplate.update("""
            INSERT INTO workspace_types (
                code, name, is_active
            )
            VALUES ('PERSONAL', '個人工作區', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_member_roles (
                code, name, is_active
            )
            VALUES ('OWNER', '工作區擁有者', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (
                code, name, is_active
            )
            VALUES ('CHART_OF_ACCOUNT', '會計科目管理', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id,
                code, name, is_active
            )
            SELECT id, 'CHART_OF_ACCOUNT_UPDATE',
                '修改會計科目', TRUE
            FROM workspace_permission_types
            WHERE code = 'CHART_OF_ACCOUNT'
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_member_role_permissions (
                workspace_member_role_id,
                workspace_permission_id, is_active
            )
            SELECT r.id, p.id, TRUE
            FROM workspace_member_roles r
            CROSS JOIN workspace_permissions p
            WHERE r.code = 'OWNER'
              AND p.code = 'CHART_OF_ACCOUNT_UPDATE'
            """);

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id FROM users
            WHERE email = 'test@example.com'
            """, Long.class);

        workspaceService.createWorkspace(
            userId,
            new CreateWorkspaceRequest(
                "PERSONAL",
                "會計科目稽核回滾測試",
                null
            )
        );

        Long workspaceId = jdbcTemplate.queryForObject("""
            SELECT id FROM workspaces
            WHERE name = '會計科目稽核回滾測試'
            """, Long.class);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM chart_of_accounts
            WHERE workspace_id = ?
              AND code = 'GENERAL_EXPENSE'
            """, Long.class, workspaceId);

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT account_class_id
            FROM chart_of_accounts
            WHERE id = ?
            """, Long.class, chartOfAccountId);

        var originalChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT account_class_id, code, name, note,
                is_active, updated_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId);

        // 工作區初始化完成後，才模擬稽核儲存失敗。
        doThrow(new DataIntegrityViolationException(
            "模擬會計科目異動歷程儲存失敗"
        )).when(chartOfAccountChangeLogRepository)
            .save(any(ChartOfAccountChangeLog.class));

        var request = new UpdateChartOfAccountRequest(
            accountClassId,
            "GENERAL_EXPENSE",
            "不應被保存的名稱",
            "不應被保存的備註"
        );

        assertThatThrownBy(() ->
            chartOfAccountService.updateChartOfAccount(
                userId,
                workspaceId,
                chartOfAccountId,
                request
            )
        )
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining("模擬會計科目異動歷程儲存失敗");

        // 確認科目修改已完整回滾。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT account_class_id, code, name, note,
                is_active, updated_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .isEqualTo(originalChartOfAccount);

        // 只保留原本成功初始化的歷程。
        var changeTypeCodes = jdbcTemplate.queryForList("""
            SELECT ct.code
            FROM chart_of_account_change_logs cl
            JOIN chart_of_account_change_types ct
                ON ct.id = cl.chart_of_account_change_type_id
            WHERE cl.chart_of_account_id = ?
            """, String.class, chartOfAccountId);

        assertThat(changeTypeCodes)
            .containsExactly("INITIALIZED");
    }
}
