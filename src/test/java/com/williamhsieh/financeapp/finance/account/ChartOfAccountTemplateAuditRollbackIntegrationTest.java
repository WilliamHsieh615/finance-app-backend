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

import com.williamhsieh.financeapp.finance.account.dto.request.CreateChartOfAccountTemplateRequest;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplateChangeLog;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountTemplateChangeLogRepository;
import com.williamhsieh.financeapp.finance.account.service.ChartOfAccountTemplateManagementService;
import com.williamhsieh.financeapp.support.IntegrationTestSupport;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountTemplateRequest;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountTemplateStatusRequest;

@TestPropertySource(properties = """
    spring.datasource.url=jdbc:h2:mem:chart_of_account_template_audit_rollback;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1
    """)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ChartOfAccountTemplateAuditRollbackIntegrationTest
    extends IntegrationTestSupport {

    @Autowired
    private ChartOfAccountTemplateManagementService
        chartOfAccountTemplateManagementService;

    @MockitoSpyBean
    private ChartOfAccountTemplateChangeLogRepository
        chartOfAccountTemplateChangeLogRepository;

    @Test
    void rollsBackChartOfAccountTemplateCreationWhenAuditSaveFails() {

        insertChartOfAccountTemplateChangeTypeDefinitions();

        jdbcTemplate.update("""
            INSERT INTO permission_types (
                code, name, is_active,
                created_date, updated_date
            )
            VALUES (
                'CHART_OF_ACCOUNT_TEMPLATE',
                '會計科目範本管理',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO permissions (
                permission_type_id,
                code, name, is_active,
                created_date, updated_date
            )
            SELECT id,
                'CHART_OF_ACCOUNT_TEMPLATE_CREATE',
                '建立會計科目範本',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM permission_types
            WHERE code = 'CHART_OF_ACCOUNT_TEMPLATE'
            """);

        jdbcTemplate.update("""
            INSERT INTO role_permissions (
                role_id, permission_id, is_active,
                created_date, updated_date
            )
            SELECT r.id, p.id, TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM roles r
            CROSS JOIN permissions p
            WHERE r.code = 'ADMIN'
                AND p.code = 'CHART_OF_ACCOUNT_TEMPLATE_CREATE'
            """);

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM users
            WHERE email = 'test@example.com'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO user_roles (
                user_id, role_id, is_active,
                created_date, updated_date
            )
            SELECT ?, id, TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM roles
            WHERE code = 'ADMIN'
            """, userId);

        // 模擬異動歷程儲存失敗。
        doThrow(new DataIntegrityViolationException(
            "模擬會計科目範本異動歷程儲存失敗"
        )).when(chartOfAccountTemplateChangeLogRepository)
            .save(any(ChartOfAccountTemplateChangeLog.class));

        var request = new CreateChartOfAccountTemplateRequest(
            "COMPANY",
            "公司會計科目範本",
            "不應被保存的會計科目範本"
        );

        assertThatThrownBy(() ->
            chartOfAccountTemplateManagementService
                .createChartOfAccountTemplate(
                    userId,
                    request
                )
        )
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining(
            "模擬會計科目範本異動歷程儲存失敗"
        );

        // 確認範本建立已完整回滾。
        Long templateCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """, Long.class);

        assertThat(templateCount).isZero();

        // 確認沒有留下異動紀錄。
        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs
            """, Long.class);

        assertThat(changeLogCount).isZero();
    }

    @Test
    void rollsBackChartOfAccountTemplateUpdateWhenAuditSaveFails() {

        insertAccountClassDefinitions();
        insertChartOfAccountTemplateDefinitions();
        insertChartOfAccountTemplateChangeTypeDefinitions();

        jdbcTemplate.update("""
            INSERT INTO permission_types (
                code, name, is_active,
                created_date, updated_date
            )
            VALUES (
                'CHART_OF_ACCOUNT_TEMPLATE',
                '會計科目範本管理',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO permissions (
                permission_type_id,
                code, name, is_active,
                created_date, updated_date
            )
            SELECT id,
                'CHART_OF_ACCOUNT_TEMPLATE_UPDATE',
                '修改會計科目範本',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM permission_types
            WHERE code = 'CHART_OF_ACCOUNT_TEMPLATE'
            """);

        jdbcTemplate.update("""
            INSERT INTO role_permissions (
                role_id, permission_id, is_active,
                created_date, updated_date
            )
            SELECT r.id, p.id, TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM roles r
            CROSS JOIN permissions p
            WHERE r.code = 'ADMIN'
                AND p.code = 'CHART_OF_ACCOUNT_TEMPLATE_UPDATE'
            """);

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM users
            WHERE email = 'test@example.com'
            """,
            Long.class
        );

        jdbcTemplate.update("""
            INSERT INTO user_roles (
                user_id, role_id, is_active,
                created_date, updated_date
            )
            SELECT ?, id, TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM roles
            WHERE code = 'ADMIN'
            """,
            userId
        );

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        var originalChartOfAccountTemplate = jdbcTemplate.queryForMap("""
            SELECT code, name, note,
                is_active, created_date,
                updated_date, deleted_date
            FROM chart_of_account_templates
            WHERE id = ?
            """,
            templateId
        );

        // 模擬異動歷程儲存失敗。
        doThrow(new DataIntegrityViolationException(
            "模擬會計科目範本異動歷程儲存失敗"
        )).when(chartOfAccountTemplateChangeLogRepository)
            .save(any(ChartOfAccountTemplateChangeLog.class));

        var request = new UpdateChartOfAccountTemplateRequest(
            "不應被保存的名稱",
            "不應被保存的備註"
        );

        assertThatThrownBy(() ->
            chartOfAccountTemplateManagementService
                .updateChartOfAccountTemplate(
                    userId,
                    templateId,
                    request
                )
        )
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining(
            "模擬會計科目範本異動歷程儲存失敗"
        );

        // 確認範本修改已完整回滾。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, note,
                is_active, created_date,
                updated_date, deleted_date
            FROM chart_of_account_templates
            WHERE id = ?
            """,
            templateId
        )).isEqualTo(originalChartOfAccountTemplate);

        // 確認沒有留下異動紀錄。
        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs
            WHERE chart_of_account_template_id = ?
            """,
            Long.class,
            templateId
        );

        assertThat(changeLogCount).isZero();
    }

    @Test
    void rollsBackChartOfAccountTemplateStatusUpdateWhenAuditSaveFails() {

        insertChartOfAccountTemplateChangeTypeDefinitions();

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_templates (
                code, name, note, is_active
            )
            VALUES (
                'COMPANY',
                '公司會計科目範本',
                '適用於公司及企業組織',
                TRUE
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO permission_types (
                code, name, is_active,
                created_date, updated_date
            )
            VALUES (
                'CHART_OF_ACCOUNT_TEMPLATE',
                '會計科目範本管理',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO permissions (
                permission_type_id,
                code, name, is_active,
                created_date, updated_date
            )
            SELECT id,
                'CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE',
                '變更會計科目範本啟用狀態',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM permission_types
            WHERE code = 'CHART_OF_ACCOUNT_TEMPLATE'
            """);

        jdbcTemplate.update("""
            INSERT INTO role_permissions (
                role_id, permission_id, is_active,
                created_date, updated_date
            )
            SELECT r.id, p.id, TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM roles r
            CROSS JOIN permissions p
            WHERE r.code = 'ADMIN'
                AND p.code = 'CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE'
            """);

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM users
            WHERE email = 'test@example.com'
            """,
            Long.class
        );

        jdbcTemplate.update("""
            INSERT INTO user_roles (
                user_id, role_id, is_active,
                created_date, updated_date
            )
            SELECT ?, id, TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM roles
            WHERE code = 'ADMIN'
            """,
            userId
        );

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        var originalChartOfAccountTemplate = jdbcTemplate.queryForMap("""
            SELECT code, name, note,
                is_active, created_date,
                updated_date, deleted_date
            FROM chart_of_account_templates
            WHERE id = ?
            """,
            templateId
        );

        // 模擬異動歷程儲存失敗。
        doThrow(new DataIntegrityViolationException(
            "模擬會計科目範本異動歷程儲存失敗"
        )).when(chartOfAccountTemplateChangeLogRepository)
            .save(any(ChartOfAccountTemplateChangeLog.class));

        var request = new UpdateChartOfAccountTemplateStatusRequest(
            false
        );

        assertThatThrownBy(() ->
            chartOfAccountTemplateManagementService
                .updateChartOfAccountTemplateStatus(
                    userId,
                    templateId,
                    request
                )
        )
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining(
            "模擬會計科目範本異動歷程儲存失敗"
        );

        // 確認範本狀態變更已完整回滾。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, note,
                is_active, created_date,
                updated_date, deleted_date
            FROM chart_of_account_templates
            WHERE id = ?
            """,
            templateId
        )).isEqualTo(originalChartOfAccountTemplate);

        // 確認沒有留下異動紀錄。
        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs
            WHERE chart_of_account_template_id = ?
            """,
            Long.class,
            templateId
        );

        assertThat(changeLogCount).isZero();
    }

    @Test
    void rollsBackChartOfAccountTemplateDeletionWhenAuditSaveFails() {

        insertChartOfAccountTemplateChangeTypeDefinitions();

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_templates (
                code, name, note, is_active
            )
            VALUES (
                'COMPANY',
                '公司會計科目範本',
                '適用於公司及企業組織',
                FALSE
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO permission_types (
                code, name, is_active,
                created_date, updated_date
            )
            VALUES (
                'CHART_OF_ACCOUNT_TEMPLATE',
                '會計科目範本管理',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO permissions (
                permission_type_id,
                code, name, is_active,
                created_date, updated_date
            )
            SELECT id,
                'CHART_OF_ACCOUNT_TEMPLATE_DELETE',
                '軟刪除會計科目範本',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM permission_types
            WHERE code = 'CHART_OF_ACCOUNT_TEMPLATE'
            """);

        jdbcTemplate.update("""
            INSERT INTO role_permissions (
                role_id, permission_id, is_active,
                created_date, updated_date
            )
            SELECT r.id, p.id, TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM roles r
            CROSS JOIN permissions p
            WHERE r.code = 'ADMIN'
                AND p.code = 'CHART_OF_ACCOUNT_TEMPLATE_DELETE'
            """);

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM users
            WHERE email = 'test@example.com'
            """,
            Long.class
        );

        jdbcTemplate.update("""
            INSERT INTO user_roles (
                user_id, role_id, is_active,
                created_date, updated_date
            )
            SELECT ?, id, TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM roles
            WHERE code = 'ADMIN'
            """,
            userId
        );

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        var originalChartOfAccountTemplate = jdbcTemplate.queryForMap("""
            SELECT code, name, note,
                is_active, created_date,
                updated_date, deleted_date
            FROM chart_of_account_templates
            WHERE id = ?
            """,
            templateId
        );

        // 模擬異動歷程儲存失敗。
        doThrow(new DataIntegrityViolationException(
            "模擬會計科目範本異動歷程儲存失敗"
        )).when(chartOfAccountTemplateChangeLogRepository)
            .save(any(ChartOfAccountTemplateChangeLog.class));

        assertThatThrownBy(() ->
            chartOfAccountTemplateManagementService
                .softDeleteChartOfAccountTemplate(
                    userId,
                    templateId
                )
        )
        .isInstanceOf(DataIntegrityViolationException.class)
        .hasMessageContaining(
            "模擬會計科目範本異動歷程儲存失敗"
        );

        // 確認範本軟刪除已完整回滾。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, note,
                is_active, created_date,
                updated_date, deleted_date
            FROM chart_of_account_templates
            WHERE id = ?
            """,
            templateId
        )).isEqualTo(originalChartOfAccountTemplate);

        // 確認沒有留下異動紀錄。
        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs
            WHERE chart_of_account_template_id = ?
            """,
            Long.class,
            templateId
        );

        assertThat(changeLogCount).isZero();
    }
}
