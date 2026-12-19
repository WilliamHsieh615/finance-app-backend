package com.williamhsieh.financeapp.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;

import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.support.IntegrationTestSupport;
import com.williamhsieh.financeapp.workspace.dto.request.CreateWorkspaceRequest;
import com.williamhsieh.financeapp.workspace.service.WorkspaceService;

@TestPropertySource(properties = """
    spring.datasource.url=jdbc:h2:mem:workspace_coa_rollback;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1
    """)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class WorkspaceChartOfAccountRollbackIntegrationTest
    extends IntegrationTestSupport {

    @Autowired
    private WorkspaceService workspaceService;

    @Test
    void rollsBackWorkspaceWhenChartOfAccountInitializationFails() {

        insertWorkspaceCreatePermission();

        jdbcTemplate.update("""
            INSERT INTO workspace_types (code, name, is_active)
            VALUES ('PERSONAL', '個人工作區', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_member_roles (code, name, is_active)
            VALUES ('OWNER', '工作區擁有者', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO normal_balance_types (
                code, name, is_active, created_date, updated_date
            )
            VALUES
                ('DEBIT', '借方', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                ('CREDIT', '貸方', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        // 建立完整的五種科目類別。
        jdbcTemplate.update("""
            INSERT INTO account_classes (
                normal_balance_type_id, code, name, net_worth_direction,
                is_active, created_date, updated_date
            )
            SELECT nb.id, fixture.code, fixture.name, fixture.direction,
                TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM (
                SELECT 'DEBIT' AS balance_code, 'ASSET' AS code,
                    '資產' AS name, 1 AS direction
                UNION ALL SELECT 'CREDIT', 'LIABILITY', '負債', -1
                UNION ALL SELECT 'CREDIT', 'EQUITY', '權益', 0
                UNION ALL SELECT 'CREDIT', 'INCOME', '收入', 0
                UNION ALL SELECT 'DEBIT', 'EXPENSE', '費用', 0
            ) fixture
            JOIN normal_balance_types nb
                ON nb.code = fixture.balance_code
            """);

        insertChartOfAccountTemplateDefinitions();

        insertChartOfAccountChangeTypeDefinitions();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_items
            """, Long.class))
            .isEqualTo(7L);

        // 模擬範本引用的科目類別被停用。
        int deactivatedAccountClassCount = jdbcTemplate.update("""
            UPDATE account_classes
            SET is_active = FALSE
            WHERE code = 'EXPENSE'
            """);

        assertThat(deactivatedAccountClassCount).isEqualTo(1);

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id FROM users WHERE email = 'test@example.com'
            """, Long.class);

        var request = new CreateWorkspaceRequest(
            "PERSONAL",
            "會計科目初始化回滾測試",
            null
        );

        assertThatThrownBy(() ->
            workspaceService.createWorkspace(userId, request)
        ).isInstanceOfSatisfying(
            BusinessException.class,
            exception -> assertThat(exception.getCode())
                .isEqualTo("ACCOUNT_CLASS_UNAVAILABLE")
        );

        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM workspaces", Long.class
        )).isZero();

        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM workspace_members", Long.class
        )).isZero();

        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM chart_of_accounts", Long.class
        )).isZero();

        assertThat(jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM chart_of_account_change_logs",
            Long.class
        )).isZero();
    }
}
