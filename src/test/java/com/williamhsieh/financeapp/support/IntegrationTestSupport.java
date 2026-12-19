package com.williamhsieh.financeapp.support;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.williamhsieh.financeapp.notification.port.EmailSender;
import com.williamhsieh.financeapp.notification.port.SmsSender;

import org.junit.jupiter.api.BeforeEach;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class IntegrationTestSupport {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected JwtEncoder jwtEncoder;

    @Autowired
    protected JwtDecoder jwtDecoder;

    @MockitoBean
    protected EmailSender emailSender;

    @MockitoBean
    protected SmsSender smsSender;

    @BeforeEach
    protected void setUpBaseTestData() {
        clearTestData();
        insertLoginStatuses();
        insertAuthEventTypes();
        insertLanguage();
        insertAuthorizationData();
        insertUserRoleAssignmentTypes();
        insertRolePermissionAssignmentTypes();
        insertPermissionChangeTypes();
        insertRoleChangeTypes();
        insertUserAccountStatuses();
        insertUser();
        insertUserRole();
    }

    protected void clearTestData() {
        jdbcTemplate.update(
            "DELETE FROM role_change_logs"
        );

        jdbcTemplate.update(
            "DELETE FROM role_change_types"
        );

        jdbcTemplate.update(
            "DELETE FROM permission_change_logs"
        );

        jdbcTemplate.update(
            "DELETE FROM permission_change_types"
        );

        jdbcTemplate.update(
            "DELETE FROM role_permission_assignment_logs"
        );

        jdbcTemplate.update(
            "DELETE FROM role_permission_assignment_types"
        );

        jdbcTemplate.update(
            "DELETE FROM user_role_assignment_logs"
        );

        jdbcTemplate.update(
            "DELETE FROM user_role_assignment_types"
        );

        jdbcTemplate.update(
            "DELETE FROM user_auth_event_logs"
        );

        jdbcTemplate.update(
            "DELETE FROM user_login_logs"
        );

        jdbcTemplate.update(
            "DELETE FROM user_refresh_tokens"
        );

        jdbcTemplate.update(
            "DELETE FROM user_email_verifications"
        );

        jdbcTemplate.update(
            "DELETE FROM user_sms_verifications"
        );

        jdbcTemplate.update(
            "DELETE FROM user_roles"
        );

        jdbcTemplate.update(
            "DELETE FROM role_permissions"
        );

        jdbcTemplate.update(
            "DELETE FROM permissions"
        );

        jdbcTemplate.update(
            "DELETE FROM permission_types"
        );

        jdbcTemplate.update(
            "DELETE FROM roles"
        );

        jdbcTemplate.update(
            "DELETE FROM user_account_status_logs"
        );

        jdbcTemplate.update(
            "DELETE FROM users"
        );

        jdbcTemplate.update(
            "DELETE FROM user_account_statuses"
        );

        jdbcTemplate.update(
            "DELETE FROM user_login_statuses"
        );

        jdbcTemplate.update(
            "DELETE FROM languages"
        );

        jdbcTemplate.update(
            "DELETE FROM user_auth_event_types"
        );
    }

    protected void insertLoginStatuses() {
        jdbcTemplate.update(
            """
            INSERT INTO user_login_statuses (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                1,
                'SUCCESS',
                '登入成功',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_login_statuses (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                2,
                'INVALID_CREDENTIALS',
                '登入資料錯誤',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_login_statuses (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                3,
                'EMAIL_NOT_VERIFIED',
                'Email 尚未驗證',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_login_statuses (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                4,
                'SMS_NOT_VERIFIED',
                '手機尚未驗證',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_login_statuses (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                5,
                'ACCOUNT_DISABLED',
                '帳號已停用',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );
    }

    protected void insertAuthEventTypes() {
        jdbcTemplate.update(
            """
            INSERT INTO user_auth_event_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                1,
                'ACCESS_TOKEN_INVALID',
                'Access Token 無效',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_auth_event_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                2,
                'ACCESS_TOKEN_EXPIRED',
                'Access Token 已過期',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_auth_event_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                3,
                'TOKEN_REFRESH_SUCCESS',
                'Refresh Token 輪替成功',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_auth_event_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                4,
                'REFRESH_TOKEN_REUSE_DETECTED',
                '偵測到 Refresh Token 重複使用',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_auth_event_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                5,
                'LOGOUT_SUCCESS',
                '登出成功',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_auth_event_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                6,
                'LOGOUT_INVALID_TOKEN',
                '登出 Token 無效',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_auth_event_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                7,
                'REFRESH_TOKEN_INVALID',
                'Refresh Token 無效',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )   
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_auth_event_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                8,
                'REFRESH_TOKEN_EXPIRED',
                'Refresh Token 已過期',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO user_auth_event_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                9,
                'REFRESH_TOKEN_REVOKED',
                'Refresh Token 已撤銷',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );
    }

    protected void insertLanguage() {
        jdbcTemplate.update(
            """
            INSERT INTO languages (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                1,
                'zh-TW',
                '繁體中文',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );
    }

    protected void insertAuthorizationData() {
        jdbcTemplate.update(
            """
            INSERT INTO permission_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                1,
                'USER',
                '個人資料',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permissions (
                id,
                permission_type_id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                1,
                1,
                'PROFILE_READ_SELF',
                '查看自己的會員資料',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO roles (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                1,
                'USER',
                '一般使用者',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO role_permissions (
                id,
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                1,
                1,
                1,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permission_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                2,
                'USER_MANAGEMENT',
                '會員管理',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );
        
        jdbcTemplate.update(
            """
            INSERT INTO permissions (
                id,
                permission_type_id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                2,
                2,
                'USER_READ',
                '查詢會員資料',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO roles (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                2,
                'SUPPORT',
                '客服人員',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO role_permissions (
                id,
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
                )
            VALUES (
                2,
                2,
                2,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permissions (
                id,
                permission_type_id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                3,
                2,
                'USER_STATUS_UPDATE',
                '變更會員帳號狀態',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO roles (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                3,
                'ADMIN',
                '系統管理員',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO role_permissions (
                id,
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                3,
                3,
                3,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permissions (
                id,
                permission_type_id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                4,
                2,
                'USER_DELETE',
                '刪除會員',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO role_permissions (
                id,
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                10,
                3,
                4,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permissions (
                id,
                permission_type_id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                5,
                2,
                'USER_READ_DELETED',
                '查看已刪除會員',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO role_permissions (
                id,
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                11,
                3,
                5,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permissions (
                id,
                permission_type_id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                6,
                2,
                'USER_RESTORE',
                '恢復已刪除會員',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO role_permissions (
                id,
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                12,
                3,
                6,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permission_types (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                3,
                'AUTHORIZATION',
                '角色與授權',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permissions (
                id,
                permission_type_id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                7,
                3,
                'ROLE_READ',
                '查看角色',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO role_permissions (
                id,
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                13,
                3,
                7,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permissions (
                id,
                permission_type_id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                8,
                3,
                'ROLE_ASSIGN',
                '指派會員角色',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO role_permissions (
                id,
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                14,
                3,
                8,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permissions (
                id,
                permission_type_id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                9,
                3,
                'PERMISSION_READ',
                '查看權限',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO role_permissions (
                id,
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                15,
                3,
                9,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO permissions (
                id,
                permission_type_id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                20,
                3,
                'ROLE_PERMISSION_MANAGE',
                '管理角色權限',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );

        jdbcTemplate.update(
            """
            INSERT INTO role_permissions (
                id,
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                20,
                3,
                20,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );
    }

    protected void insertUserRoleAssignmentTypes() {
        jdbcTemplate.update(
            """
            INSERT INTO user_role_assignment_types (
                id,
                code,
                name,
                note,
                is_active,
                created_date,
                updated_date
            )
            VALUES
                (
                    1,
                    'ASSIGNED',
                    '指派角色',
                    '將角色指派給會員',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    2,
                    'REVOKED',
                    '撤銷角色',
                    '撤銷會員目前擁有的角色',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
            """
        );
    }

    protected void
        insertRolePermissionAssignmentTypes() {

        jdbcTemplate.update(
            """
            INSERT INTO role_permission_assignment_types (
                id,
                code,
                name,
                note,
                is_active,
                created_date,
                updated_date
            )
            VALUES
                (
                    1,
                    'GRANTED',
                    '授予權限',
                    '將權限授予指定角色',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    2,
                    'REVOKED',
                    '撤銷權限',
                    '撤銷指定角色目前擁有的權限',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
            """
        );
    }

    protected void insertUserAccountStatuses() {
        jdbcTemplate.update(
            """
            INSERT INTO user_account_statuses (
                id,
                code,
                name,
                is_active,
                created_date,
                updated_date
            )
            VALUES
                (
                    1,
                    'PENDING_EMAIL_VERIFICATION',
                    '等待電子郵件驗證',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    2,
                    'ACTIVE',
                    '正常使用',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    3,
                    'SUSPENDED',
                    '已停權',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    4,
                    'LOCKED',
                    '已鎖定',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    5,
                    'DELETED',
                    '已刪除',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
            """
        );
    }

    protected void insertUser() {
        String encodedPassword =
            passwordEncoder.encode("Password123!");

        jdbcTemplate.update(
            """
            INSERT INTO users (
                id,
                country_id,
                timezone_id,
                language_id,
                user_account_status_id,
                user_number,
                name,
                nickname,
                email,
                password,
                birthday,
                phone,
                email_verified,
                sms_verified,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                100,
                NULL,
                NULL,
                1,
                2,
                'TESTUSER01',
                'Test User',
                'Tester',
                'test@example.com',
                ?,
                DATE '1990-01-01',
                '0912345678',
                TRUE,
                TRUE,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """,
            encodedPassword
        );
    }

    protected void insertUserRole() {
        jdbcTemplate.update(
            """
            INSERT INTO user_roles (
                id,
                user_id,
                role_id,
                is_active,
                created_date,
                updated_date
            )
            VALUES (
                1,
                100,
                1,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """
        );
    }

    protected void insertPermissionChangeTypes() {
        jdbcTemplate.update(
            """
            INSERT INTO permission_change_types (
                id,
                code,
                name,
                note,
                is_active,
                created_date,
                updated_date
            )
            VALUES
                (
                    1,
                    'CREATED',
                    '建立權限',
                    '建立新的 Permission 定義',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    2,
                    'UPDATED',
                    '修改權限',
                    '修改 Permission 定義',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    3,
                    'DEACTIVATED',
                    '停用權限',
                    '停用 Permission',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    4,
                    'RESTORED',
                    '恢復權限',
                    '恢復 Permission',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
            """
        );
    }

    protected void insertRoleChangeTypes() {

        jdbcTemplate.update(
            """
            INSERT INTO role_change_types (
                id,
                code,
                name,
                note,
                is_active,
                created_date,
                updated_date
            )
            VALUES
                (
                    1,
                    'CREATED',
                    '建立角色',
                    '建立新的角色定義',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    2,
                    'UPDATED',
                    '修改角色',
                    '修改角色名稱或備註',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    3,
                    'DEACTIVATED',
                    '停用角色',
                    '停用角色定義',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    4,
                    'RESTORED',
                    '恢復角色',
                    '恢復已停用的角色定義',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
            """
        );
    }

    protected void insertChartOfAccountTemplateDefinitions() {

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_templates (
                code, name, note, is_active
            )
            VALUES (
                'BASIC',
                '基礎會計科目範本',
                '工作區共用的基礎會計科目',
                TRUE
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_template_items (
                chart_of_account_template_id,
                account_class_id,
                code,
                name,
                note,
                is_system,
                is_active
            )
            SELECT
                coat.id,
                ac.id,
                fixture.code,
                fixture.name,
                fixture.note,
                TRUE,
                TRUE
            FROM (
                SELECT 'ASSET' AS class_code,
                    'CASH_ON_HAND' AS code,
                    '庫存現金' AS name,
                    '記錄現金餘額異動' AS note

                UNION ALL SELECT
                    'ASSET', 'BANK_DEPOSITS',
                    '銀行存款', '記錄銀行存款異動'

                UNION ALL SELECT
                    'ASSET', 'E_WALLET_BALANCE',
                    '電子錢包餘額', '記錄電子錢包餘額異動'

                UNION ALL SELECT
                    'LIABILITY', 'CREDIT_CARD_PAYABLE',
                    '信用卡應付款', '記錄信用卡應付款項'

                UNION ALL SELECT
                    'EQUITY', 'OPENING_BALANCE_EQUITY',
                    '期初餘額權益', '維持期初分錄借貸平衡'

                UNION ALL SELECT
                    'INCOME', 'GENERAL_INCOME',
                    '一般收入', '記錄一般性收入'

                UNION ALL SELECT
                    'EXPENSE', 'GENERAL_EXPENSE',
                    '一般費用', '記錄一般性費用支出'
            ) fixture
            JOIN account_classes ac
                ON ac.code = fixture.class_code
            JOIN chart_of_account_templates coat
                ON coat.code = 'BASIC'
            """);
    }

    protected void insertWorkspaceCreatePermission() {

        jdbcTemplate.update("""
            INSERT INTO permission_types (
                code, name, note, is_active,
                created_date, updated_date
            )
            VALUES (
                'WORKSPACE_MANAGEMENT',
                '工作區管理',
                '工作區相關全域權限',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO permissions (
                permission_type_id,
                code, name, note, is_active,
                created_date, updated_date
            )
            SELECT id,
                'WORKSPACE_CREATE',
                '建立工作區',
                '允許使用者建立自己的工作區',
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM permission_types
            WHERE code = 'WORKSPACE_MANAGEMENT'
            """);

        jdbcTemplate.update("""
            INSERT INTO role_permissions (
                role_id, permission_id, is_active,
                created_date, updated_date
            )
            SELECT r.id, p.id, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM roles r
            CROSS JOIN permissions p
            WHERE r.code = 'USER'
            AND p.code = 'WORKSPACE_CREATE'
            """);
    }

    protected void insertAccountClassDefinitions() {
        jdbcTemplate.update("""
            INSERT INTO normal_balance_types (
                code, name, is_active, created_date, updated_date
            )
            VALUES
                ('DEBIT', '借方', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                ('CREDIT', '貸方', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO account_classes (
                normal_balance_type_id, code, name, net_worth_direction,
                is_active, created_date, updated_date
            )
            SELECT id, 'ASSET', '資產', 1, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM normal_balance_types WHERE code = 'DEBIT'
            """);

        jdbcTemplate.update("""
            INSERT INTO account_classes (
                normal_balance_type_id, code, name, net_worth_direction,
                is_active, created_date, updated_date
            )
            SELECT id, 'LIABILITY', '負債', -1, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM normal_balance_types WHERE code = 'CREDIT'
            """);

        jdbcTemplate.update("""
            INSERT INTO account_classes (
                normal_balance_type_id, code, name, net_worth_direction,
                is_active, created_date, updated_date
            )
            SELECT id, 'EQUITY', '權益', 0, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM normal_balance_types WHERE code = 'CREDIT'
            """);

        jdbcTemplate.update("""
            INSERT INTO account_classes (
                normal_balance_type_id, code, name, net_worth_direction,
                is_active, created_date, updated_date
            )
            SELECT id, 'INCOME', '收入', 0, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM normal_balance_types WHERE code = 'CREDIT'
            """);

        jdbcTemplate.update("""
            INSERT INTO account_classes (
                normal_balance_type_id, code, name, net_worth_direction,
                is_active, created_date, updated_date
            )
            SELECT id, 'EXPENSE', '費用', 0, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM normal_balance_types WHERE code = 'DEBIT'
            """);
    }

    protected void insertChartOfAccountChangeTypeDefinitions() {

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_change_types (
                code, name, is_active
            )
            VALUES
                ('INITIALIZED', '系統初始化科目', TRUE),
                ('CREATED', '建立自訂科目', TRUE),
                ('UPDATED', '修改會計科目', TRUE),
                ('DEACTIVATED', '停用會計科目', TRUE),
                ('REACTIVATED', '恢復啟用會計科目', TRUE),
                ('DELETED', '軟刪除會計科目', TRUE)
            """);
    }

    protected void insertChartOfAccountTemplateChangeTypeDefinitions() {

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_template_change_types (
                code, name, is_active
            )
            VALUES
                ('CREATED', '建立會計科目範本', TRUE),
                ('UPDATED', '修改會計科目範本', TRUE),
                ('DEACTIVATED', '停用會計科目範本', TRUE),
                ('REACTIVATED', '恢復啟用會計科目範本', TRUE),
                ('DELETED', '軟刪除會計科目範本', TRUE)
            """);
    }
}