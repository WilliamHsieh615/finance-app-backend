package com.williamhsieh.financeapp.finance.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.beans.factory.annotation.Autowired;

import jakarta.persistence.EntityManager;

import com.jayway.jsonpath.JsonPath;

import com.williamhsieh.financeapp.support.IntegrationTestSupport;

@Transactional
class ChartOfAccountIntegrationTest extends IntegrationTestSupport {

    private static final String PATH =
        "/api/v1/workspaces/{workspaceId}/chart-of-accounts";

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void insertWorkspaceDefinitions() {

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

        insertAccountClassDefinitions();
        insertChartOfAccountTemplateDefinitions();
        insertWorkspaceCreatePermission();
        insertChartOfAccountPermissions();
        insertChartOfAccountChangeTypeDefinitions();
    }

    @Test
    void rejectsChartOfAccountListWithoutAccessToken()
        throws Exception {

        mockMvc.perform(
                get(PATH, 1L)
            )
            .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsChartOfAccountsForAuthorizedWorkspaceMember()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_READ"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目查詢測試"
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                get(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(7))
            .andExpect(jsonPath("$[0].workspaceId").value(workspaceId))
            .andExpect(jsonPath("$[0].code").value("BANK_DEPOSITS"))
            .andExpect(jsonPath("$[0].name").value("銀行存款"))
            .andExpect(jsonPath("$[0].accountClassCode").value("ASSET"))
            .andExpect(jsonPath("$[0].normalBalanceCode").value("DEBIT"))
            .andExpect(jsonPath("$[0].system").value(true))
            .andExpect(jsonPath("$[0].active").value(true))
            .andExpect(jsonPath("$[0].createdDate").isNotEmpty())
            .andExpect(jsonPath("$[0].updatedDate").isNotEmpty())
            .andExpect(jsonPath("$[6].code").value("OPENING_BALANCE_EQUITY"));
    }

    @Test
    void rejectsChartOfAccountListWithoutReadPermission()
        throws Exception {

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "無會計科目查詢權限測試"
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                get(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code")
                .value("WORKSPACE_PERMISSION_DENIED"));
    }

    @Test
    void rejectsChartOfAccountListFromOtherWorkspace()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_READ"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "自己的工作區"
        );

        // 建立另一位使用者。
        jdbcTemplate.update("""
            INSERT INTO users (
                language_id, user_account_status_id, user_number,
                name, nickname, email, password, birthday, phone,
                email_verified, sms_verified, is_active,
                created_date, updated_date
            )
            SELECT language_id, user_account_status_id, 'TESTUSER02',
                'Other User', 'Other', 'other@example.com', password,
                birthday, '0987654321',
                TRUE, TRUE, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = 'test@example.com'
            """);

        // 建立另一位使用者的工作區。
        jdbcTemplate.update("""
            INSERT INTO workspaces (
                workspace_type_id, name,
                created_by_user_id, is_active
            )
            SELECT t.id, '其他使用者的工作區', u.id, TRUE
            FROM workspace_types t
            CROSS JOIN users u
            WHERE t.code = 'PERSONAL'
            AND u.email = 'other@example.com'
            """);

        Long otherWorkspaceId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM workspaces
            WHERE name = '其他使用者的工作區'
            """, Long.class);

        assertThat(otherWorkspaceId)
            .isNotNull()
            .isNotEqualTo(workspaceId);

        jdbcTemplate.update("""
            INSERT INTO workspace_members (
                workspace_id, user_id,
                workspace_member_role_id, is_active
            )
            SELECT w.id, w.created_by_user_id, r.id, TRUE
            FROM workspaces w
            CROSS JOIN workspace_member_roles r
            WHERE w.id = ?
            AND r.code = 'OWNER'
            """, otherWorkspaceId);

        // 替另一個工作區建立會計科目，確保確實有資料可以查詢。
        int insertedCount = jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            SELECT ?, id,
                'PRIVATE_EXPENSE', '其他工作區專用費用',
                FALSE, TRUE
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, otherWorkspaceId);

        assertThat(insertedCount).isEqualTo(1);

        entityManager.flush();
        entityManager.clear();

        // 查詢自己的工作區，確認只取得自己的七個科目。
        mockMvc.perform(
                get(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(7));

        // 嘗試查詢其他工作區，必須被拒絕。
        mockMvc.perform(
                get(PATH, otherWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code")
                .value("WORKSPACE_PERMISSION_DENIED"));
    }

    @Test
    void returnsInactiveChartOfAccountsButExcludesDeletedOnes()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_READ"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目狀態測試"
        );

        // 建立已停用的自訂科目。
        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            SELECT ?, id,
                'INACTIVE_EXPENSE', '已停用費用科目',
                FALSE, FALSE
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, workspaceId);

        // 建立已軟刪除的自訂科目。
        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active, deleted_date
            )
            SELECT ?, id,
                'DELETED_EXPENSE', '已刪除費用科目',
                FALSE, FALSE, CURRENT_TIMESTAMP
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, workspaceId);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                get(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(8))
            .andExpect(jsonPath("$[*].code").value(
                org.hamcrest.Matchers.hasItem("INACTIVE_EXPENSE")
            ))
            .andExpect(jsonPath(
                "$[?(@.code == 'INACTIVE_EXPENSE')].active"
            ).value(org.hamcrest.Matchers.contains(false)))
            .andExpect(jsonPath("$[*].code").value(
                org.hamcrest.Matchers.not(
                    org.hamcrest.Matchers.hasItem("DELETED_EXPENSE")
                )
            ));
    }

    @Test
    void createsCustomChartOfAccount() throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "新增會計科目測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "advertising_expense",
                "name": " 廣告費 ",
                "note": " 記錄廣告及行銷相關費用 "
            }
            """.formatted(accountClassId);

        String response = mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.workspaceId").value(workspaceId))
            .andExpect(jsonPath("$.accountClassId").value(accountClassId))
            .andExpect(jsonPath("$.accountClassCode").value("EXPENSE"))
            .andExpect(jsonPath("$.normalBalanceCode").value("DEBIT"))
            .andExpect(jsonPath("$.code").value("ADVERTISING_EXPENSE"))
            .andExpect(jsonPath("$.name").value("廣告費"))
            .andExpect(jsonPath("$.note").value("記錄廣告及行銷相關費用"))
            .andExpect(jsonPath("$.system").value(false))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.createdDate").isNotEmpty())
            .andExpect(jsonPath("$.updatedDate").isNotEmpty())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number chartOfAccountId = JsonPath.read(response, "$.id");

        entityManager.flush();
        entityManager.clear();

        var savedChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT workspace_id, account_class_id,
                code, name, note, is_system,
                is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId.longValue());

        assertThat(savedChartOfAccount)
            .containsEntry("workspace_id", workspaceId)
            .containsEntry("account_class_id", accountClassId)
            .containsEntry("code", "ADVERTISING_EXPENSE")
            .containsEntry("name", "廣告費")
            .containsEntry("note", "記錄廣告及行銷相關費用")
            .containsEntry("is_system", false)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM users
            WHERE email = 'test@example.com'
            """, Long.class);

        var changeLog = jdbcTemplate.queryForMap("""
            SELECT ct.code AS change_type_code,
                cl.changed_by_user_id,
                cl.previous_account_class_id,
                cl.new_account_class_id,
                cl.previous_code,
                cl.new_code,
                cl.previous_name,
                cl.new_name,
                cl.previous_note,
                cl.new_note,
                cl.previous_is_active,
                cl.new_is_active,
                cl.previous_deleted_date,
                cl.new_deleted_date,
                cl.changed_date
            FROM chart_of_account_change_logs cl
            JOIN chart_of_account_change_types ct
                ON ct.id = cl.chart_of_account_change_type_id
            WHERE cl.chart_of_account_id = ?
            """, chartOfAccountId.longValue());

        assertThat(changeLog)
            .containsEntry("change_type_code", "CREATED")
            .containsEntry("changed_by_user_id", userId)
            .containsEntry("previous_account_class_id", null)
            .containsEntry("new_account_class_id", accountClassId)
            .containsEntry("previous_code", null)
            .containsEntry("new_code", "ADVERTISING_EXPENSE")
            .containsEntry("previous_name", null)
            .containsEntry("new_name", "廣告費")
            .containsEntry("previous_note", null)
            .containsEntry("new_note", "記錄廣告及行銷相關費用")
            .containsEntry("previous_is_active", null)
            .containsEntry("new_is_active", true)
            .containsEntry("previous_deleted_date", null)
            .containsEntry("new_deleted_date", null);

        assertThat(changeLog.get("changed_date"))
            .isNotNull();
    }

    @Test
    void rejectsDuplicateChartOfAccountCodeInSameWorkspace()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目重複代碼測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "%s",
                "name": "%s"
            }
            """;

        // 第一次建立成功。
        mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody.formatted(
                        accountClassId,
                        "ADVERTISING_EXPENSE",
                        "廣告費"
                    ))
            )
            .andExpect(status().isCreated());

        // 使用小寫代碼及不同名稱再次建立，仍應被拒絕。
        mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody.formatted(
                        accountClassId,
                        "advertising_expense",
                        "廣告宣傳費"
                    ))
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_CODE_ALREADY_EXISTS"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'ADVERTISING_EXPENSE'
            """, Long.class, workspaceId))
            .isEqualTo(1L);

        assertThat(jdbcTemplate.queryForObject("""
            SELECT name
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'ADVERTISING_EXPENSE'
            """, String.class, workspaceId))
            .isEqualTo("廣告費");
    }

    @Test
    void allowsSameChartOfAccountCodeInDifferentWorkspaces()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        String authorization = "Bearer " + login();

        Long firstWorkspaceId = createWorkspace(
            authorization, "第一個工作區"
        );

        Long secondWorkspaceId = createWorkspace(
            authorization, "第二個工作區"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "ADVERTISING_EXPENSE",
                "name": "%s"
            }
            """;

        mockMvc.perform(
                post(PATH, firstWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody.formatted(
                        accountClassId, "個人廣告費"
                    ))
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.workspaceId").value(firstWorkspaceId));

        mockMvc.perform(
                post(PATH, secondWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody.formatted(
                        accountClassId, "公司廣告費"
                    ))
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.workspaceId").value(secondWorkspaceId));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT name
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'ADVERTISING_EXPENSE'
            """, String.class, firstWorkspaceId))
            .isEqualTo("個人廣告費");

        assertThat(jdbcTemplate.queryForObject("""
            SELECT name
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'ADVERTISING_EXPENSE'
            """, String.class, secondWorkspaceId))
            .isEqualTo("公司廣告費");

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(DISTINCT id)
            FROM chart_of_accounts
            WHERE workspace_id IN (?, ?)
            AND code = 'ADVERTISING_EXPENSE'
            """, Long.class, firstWorkspaceId, secondWorkspaceId))
            .isEqualTo(2L);
    }

    @Test
    void rejectsChartOfAccountCreationWithoutCreatePermission()
        throws Exception {

        // 只授予查詢權限。
        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_READ"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "無會計科目新增權限測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "ADVERTISING_EXPENSE",
                "name": "廣告費"
            }
            """.formatted(accountClassId);

        entityManager.flush();
        entityManager.clear();

        // 確認使用者可以正常查詢。
        mockMvc.perform(
                get(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(7));

        // 但不能新增會計科目。
        mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code")
                .value("WORKSPACE_PERMISSION_DENIED"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'ADVERTISING_EXPENSE'
            """, Long.class, workspaceId))
            .isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "NOT_FOUND",
        "INACTIVE",
        "DELETED"
    })
    void rejectsChartOfAccountCreationWithInvalidAccountClass(
        String scenario
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "無效會計科目類別測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        // 工作區初始化完成後，才變更科目類別狀態。
        switch (scenario) {

            case "NOT_FOUND" -> accountClassId =
                jdbcTemplate.queryForObject("""
                    SELECT MAX(id) + 1
                    FROM account_classes
                    """, Long.class);

            case "INACTIVE" -> jdbcTemplate.update("""
                UPDATE account_classes
                SET is_active = FALSE
                WHERE id = ?
                """, accountClassId);

            case "DELETED" -> jdbcTemplate.update("""
                UPDATE account_classes
                SET deleted_date = CURRENT_TIMESTAMP
                WHERE id = ?
                """, accountClassId);

            default -> throw new IllegalArgumentException(
                "未知的測試情境：" + scenario
            );
        }

        entityManager.flush();
        entityManager.clear();

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "ADVERTISING_EXPENSE",
                "name": "廣告費"
            }
            """.formatted(accountClassId);

        mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("ACCOUNT_CLASS_NOT_FOUND"));

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'ADVERTISING_EXPENSE'
            """, Long.class, workspaceId))
            .isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "NULL_ACCOUNT_CLASS_ID",
        "INVALID_ACCOUNT_CLASS_ID",
        "BLANK_CODE",
        "INVALID_CODE_FORMAT",
        "CODE_TOO_LONG",
        "BLANK_NAME",
        "NAME_TOO_LONG",
        "NOTE_TOO_LONG"
    })
    void rejectsChartOfAccountCreationWithInvalidRequest(
        String scenario
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目欄位驗證測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        var requestBody = new java.util.HashMap<String, Object>();

        requestBody.put("accountClassId", accountClassId);
        requestBody.put("code", "ADVERTISING_EXPENSE");
        requestBody.put("name", "廣告費");
        requestBody.put("note", "記錄廣告費用");

        switch (scenario) {
            case "NULL_ACCOUNT_CLASS_ID" ->
                requestBody.put("accountClassId", null);

            case "INVALID_ACCOUNT_CLASS_ID" ->
                requestBody.put("accountClassId", 0);

            case "BLANK_CODE" ->
                requestBody.put("code", " ");

            case "INVALID_CODE_FORMAT" ->
                requestBody.put("code", "ADVERTISING-EXPENSE");

            case "CODE_TOO_LONG" ->
                requestBody.put("code", "A".repeat(51));

            case "BLANK_NAME" ->
                requestBody.put("name", " ");

            case "NAME_TOO_LONG" ->
                requestBody.put("name", "費".repeat(101));

            case "NOTE_TOO_LONG" ->
                requestBody.put("note", "備".repeat(256));

            default -> throw new IllegalArgumentException(
                "未知的測試情境：" + scenario
            );
        }

        mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(JsonPath.parse(requestBody).jsonString())
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        entityManager.flush();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_accounts
            WHERE workspace_id = ?
            """, Long.class, workspaceId))
            .isEqualTo(7L);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsReusingInactiveOrDeletedChartOfAccountCode(
        boolean deleted
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目代碼保留測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        int insertedCount = jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active, deleted_date
            )
            VALUES (
                ?, ?, 'ADVERTISING_EXPENSE', '原本的廣告費',
                FALSE, FALSE,
                CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE NULL END
            )
            """, workspaceId, accountClassId, deleted);

        assertThat(insertedCount).isEqualTo(1);

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "ADVERTISING_EXPENSE",
                "name": "新的廣告費"
            }
            """.formatted(accountClassId);

        mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_CODE_ALREADY_EXISTS"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'ADVERTISING_EXPENSE'
            """, Long.class, workspaceId))
            .isEqualTo(1L);

        var existingChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT name, is_active, deleted_date
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'ADVERTISING_EXPENSE'
            """, workspaceId);

        assertThat(existingChartOfAccount)
            .containsEntry("name", "原本的廣告費")
            .containsEntry("is_active", false);

        if (deleted) {
            assertThat(existingChartOfAccount.get("deleted_date"))
                .isNotNull();
        } else {
            assertThat(existingChartOfAccount.get("deleted_date"))
                .isNull();
        }
    }

    @Test
    void rejectsChartOfAccountCreationInOtherWorkspace()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "自己的工作區"
        );

        // 建立另一位使用者。
        jdbcTemplate.update("""
            INSERT INTO users (
                language_id, user_account_status_id, user_number,
                name, nickname, email, password, birthday, phone,
                email_verified, sms_verified, is_active,
                created_date, updated_date
            )
            SELECT language_id, user_account_status_id, 'TESTUSER02',
                'Other User', 'Other', 'other@example.com', password,
                birthday, '0987654321',
                TRUE, TRUE, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = 'test@example.com'
            """);

        // 建立其他使用者的工作區。
        jdbcTemplate.update("""
            INSERT INTO workspaces (
                workspace_type_id, name,
                created_by_user_id, is_active
            )
            SELECT t.id, '其他使用者的工作區', u.id, TRUE
            FROM workspace_types t
            CROSS JOIN users u
            WHERE t.code = 'PERSONAL'
            AND u.email = 'other@example.com'
            """);

        Long otherWorkspaceId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM workspaces
            WHERE name = '其他使用者的工作區'
            """, Long.class);

        assertThat(otherWorkspaceId)
            .isNotNull()
            .isNotEqualTo(workspaceId);

        jdbcTemplate.update("""
            INSERT INTO workspace_members (
                workspace_id, user_id,
                workspace_member_role_id, is_active
            )
            SELECT w.id, w.created_by_user_id, r.id, TRUE
            FROM workspaces w
            CROSS JOIN workspace_member_roles r
            WHERE w.id = ?
            AND r.code = 'OWNER'
            """, otherWorkspaceId);

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "ADVERTISING_EXPENSE",
                "name": "廣告費"
            }
            """.formatted(accountClassId);

        // 在自己的工作區新增成功。
        mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isCreated());

        // 嘗試在其他工作區新增，必須被拒絕。
        mockMvc.perform(
                post(PATH, otherWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code")
                .value("WORKSPACE_PERMISSION_DENIED"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'ADVERTISING_EXPENSE'
            """, Long.class, otherWorkspaceId))
            .isZero();
    }

    @Test
    void updatesUnusedCustomChartOfAccount() throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "修改會計科目測試"
        );

        Long expenseAccountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        Long assetAccountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'ASSET'
            """, Long.class);

        String createRequest = """
            {
                "accountClassId": %d,
                "code": "ADVERTISING_EXPENSE",
                "name": "廣告費",
                "note": "原本的備註"
            }
            """.formatted(expenseAccountClassId);

        String response = mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(createRequest)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number chartOfAccountId = JsonPath.read(response, "$.id");

        String updateRequest = """
            {
                "accountClassId": %d,
                "code": "prepaid_expense",
                "name": " 預付費用 ",
                "note": " 尚未認列的預付費用 "
            }
            """.formatted(assetAccountClassId);

        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(updateRequest)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id")
                .value(chartOfAccountId.longValue()))
            .andExpect(jsonPath("$.workspaceId").value(workspaceId))
            .andExpect(jsonPath("$.accountClassId")
                .value(assetAccountClassId))
            .andExpect(jsonPath("$.accountClassCode").value("ASSET"))
            .andExpect(jsonPath("$.code").value("PREPAID_EXPENSE"))
            .andExpect(jsonPath("$.name").value("預付費用"))
            .andExpect(jsonPath("$.note").value("尚未認列的預付費用"))
            .andExpect(jsonPath("$.system").value(false))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.updatedDate").isNotEmpty());

        entityManager.flush();
        entityManager.clear();

        var savedChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT workspace_id, account_class_id,
                code, name, note, is_system,
                is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId.longValue());

        assertThat(savedChartOfAccount)
            .containsEntry("workspace_id", workspaceId)
            .containsEntry("account_class_id", assetAccountClassId)
            .containsEntry("code", "PREPAID_EXPENSE")
            .containsEntry("name", "預付費用")
            .containsEntry("note", "尚未認列的預付費用")
            .containsEntry("is_system", false)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM users
            WHERE email = 'test@example.com'
            """, Long.class);

        var changeLog = jdbcTemplate.queryForMap("""
            SELECT ct.code AS change_type_code,
                cl.changed_by_user_id,
                cl.previous_account_class_id,
                cl.new_account_class_id,
                cl.previous_code,
                cl.new_code,
                cl.previous_name,
                cl.new_name,
                cl.previous_note,
                cl.new_note,
                cl.previous_is_active,
                cl.new_is_active,
                cl.previous_deleted_date,
                cl.new_deleted_date,
                cl.changed_date
            FROM chart_of_account_change_logs cl
            JOIN chart_of_account_change_types ct
                ON ct.id = cl.chart_of_account_change_type_id
            WHERE cl.chart_of_account_id = ?
            AND ct.code = 'UPDATED'
            """, chartOfAccountId.longValue());

        assertThat(changeLog)
            .containsEntry("change_type_code", "UPDATED")
            .containsEntry("changed_by_user_id", userId)
            .containsEntry(
                "previous_account_class_id", expenseAccountClassId
            )
            .containsEntry(
                "new_account_class_id", assetAccountClassId
            )
            .containsEntry("previous_code", "ADVERTISING_EXPENSE")
            .containsEntry("new_code", "PREPAID_EXPENSE")
            .containsEntry("previous_name", "廣告費")
            .containsEntry("new_name", "預付費用")
            .containsEntry("previous_note", "原本的備註")
            .containsEntry("new_note", "尚未認列的預付費用")
            .containsEntry("previous_is_active", true)
            .containsEntry("new_is_active", true)
            .containsEntry("previous_deleted_date", null)
            .containsEntry("new_deleted_date", null);

        assertThat(changeLog.get("changed_date"))
            .isNotNull();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_change_logs
            WHERE chart_of_account_id = ?
            """, Long.class, chartOfAccountId.longValue()))
            .isEqualTo(2L);
    }

    @Test
    void updatesSystemChartOfAccountNameAndNote()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "系統會計科目修改測試"
        );

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, Long.class, workspaceId);

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "GENERAL_EXPENSE",
                "name": "日常生活費用",
                "note": "記錄日常生活相關支出"
            }
            """.formatted(accountClassId);

        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(chartOfAccountId))
            .andExpect(jsonPath("$.code").value("GENERAL_EXPENSE"))
            .andExpect(jsonPath("$.accountClassCode").value("EXPENSE"))
            .andExpect(jsonPath("$.name").value("日常生活費用"))
            .andExpect(jsonPath("$.note").value("記錄日常生活相關支出"))
            .andExpect(jsonPath("$.system").value(true))
            .andExpect(jsonPath("$.active").value(true));

        entityManager.flush();
        entityManager.clear();

        var savedChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT account_class_id, code, name,
                note, is_system, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId);

        assertThat(savedChartOfAccount)
            .containsEntry("account_class_id", accountClassId)
            .containsEntry("code", "GENERAL_EXPENSE")
            .containsEntry("name", "日常生活費用")
            .containsEntry("note", "記錄日常生活相關支出")
            .containsEntry("is_system", true)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);

        // 確認平台原始範本沒有受到影響。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT item.name
            FROM chart_of_account_template_items item
            JOIN chart_of_account_templates template
                ON template.id = item.chart_of_account_template_id
            WHERE template.code = 'BASIC'
            AND item.code = 'GENERAL_EXPENSE'
            """, String.class))
            .isEqualTo("一般費用");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "CHANGE_CODE",
        "CHANGE_ACCOUNT_CLASS"
    })
    void rejectsChangingSystemChartOfAccountDefinition(
        String scenario
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "系統科目定義保護測試"
        );

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, Long.class, workspaceId);

        Long expenseAccountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        Long assetAccountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'ASSET'
            """, Long.class);

        String code = "GENERAL_EXPENSE";
        Long accountClassId = expenseAccountClassId;

        switch (scenario) {
            case "CHANGE_CODE" ->
                code = "NEW_GENERAL_EXPENSE";

            case "CHANGE_ACCOUNT_CLASS" ->
                accountClassId = assetAccountClassId;

            default -> throw new IllegalArgumentException(
                "未知的測試情境：" + scenario
            );
        }

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "%s",
                "name": "不應被修改的名稱",
                "note": "不應被修改的備註"
            }
            """.formatted(accountClassId, code);

        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("SYSTEM_CHART_OF_ACCOUNT_IMMUTABLE"));

        entityManager.flush();
        entityManager.clear();

        var unchangedChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT account_class_id, code, name,
                note, is_system, is_active
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId);

        assertThat(unchangedChartOfAccount)
            .containsEntry("account_class_id", expenseAccountClassId)
            .containsEntry("code", "GENERAL_EXPENSE")
            .containsEntry("name", "一般費用")
            .containsEntry("note", "記錄一般性費用支出")
            .containsEntry("is_system", true)
            .containsEntry("is_active", true);
    }

    @Test
    void rejectsUpdatingChartOfAccountToDuplicateCode()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "修改會計科目重複代碼測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String createRequest = """
            {
                "accountClassId": %d,
                "code": "ADVERTISING_EXPENSE",
                "name": "廣告費"
            }
            """.formatted(accountClassId);

        String response = mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(createRequest)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number chartOfAccountId = JsonPath.read(response, "$.id");

        // 嘗試修改成已存在的系統科目代碼。
        String updateRequest = """
            {
                "accountClassId": %d,
                "code": "general_expense",
                "name": "新的費用名稱"
            }
            """.formatted(accountClassId);

        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(updateRequest)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_CODE_ALREADY_EXISTS"));

        entityManager.flush();
        entityManager.clear();

        var unchangedChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT code, name, account_class_id
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId.longValue());

        assertThat(unchangedChartOfAccount)
            .containsEntry("code", "ADVERTISING_EXPENSE")
            .containsEntry("name", "廣告費")
            .containsEntry("account_class_id", accountClassId);

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, Long.class, workspaceId))
            .isEqualTo(1L);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "CHANGE_CODE",
        "CHANGE_ACCOUNT_CLASS"
    })
    void rejectsChangingChartOfAccountReferencedByAccount(
        String scenario
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "已引用科目保護測試"
        );

        Long assetAccountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'ASSET'
            """, Long.class);

        Long expenseAccountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String createRequest = """
            {
                "accountClassId": %d,
                "code": "CUSTOM_ASSET",
                "name": "自訂資產科目"
            }
            """.formatted(assetAccountClassId);

        String response = mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(createRequest)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number chartOfAccountId = JsonPath.read(response, "$.id");

        Long accountId = createAccountReferencingChartOfAccount(
            workspaceId, chartOfAccountId.longValue()
        );

        String code = "CUSTOM_ASSET";
        Long accountClassId = assetAccountClassId;

        switch (scenario) {
            case "CHANGE_CODE" ->
                code = "NEW_CUSTOM_ASSET";

            case "CHANGE_ACCOUNT_CLASS" ->
                accountClassId = expenseAccountClassId;

            default -> throw new IllegalArgumentException(
                "未知的測試情境：" + scenario
            );
        }

        String updateRequest = """
            {
                "accountClassId": %d,
                "code": "%s",
                "name": "不應被修改的名稱"
            }
            """.formatted(accountClassId, code);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(updateRequest)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_IN_USE"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, account_class_id
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId.longValue()))
            .containsEntry("code", "CUSTOM_ASSET")
            .containsEntry("name", "自訂資產科目")
            .containsEntry("account_class_id", assetAccountClassId);

        assertThat(jdbcTemplate.queryForObject("""
            SELECT chart_of_account_id
            FROM accounts
            WHERE id = ?
            """, Long.class, accountId))
            .isEqualTo(chartOfAccountId.longValue());
    }

    @Test
    void updatesNameAndNoteOfChartOfAccountReferencedByAccount()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "已引用科目名稱修改測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'ASSET'
            """, Long.class);

        String createRequest = """
            {
                "accountClassId": %d,
                "code": "CUSTOM_ASSET",
                "name": "自訂資產科目",
                "note": "原本的備註"
            }
            """.formatted(accountClassId);

        String response = mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(createRequest)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number chartOfAccountId = JsonPath.read(response, "$.id");

        Long accountId = createAccountReferencingChartOfAccount(
            workspaceId, chartOfAccountId.longValue()
        );

        String updateRequest = """
            {
                "accountClassId": %d,
                "code": "CUSTOM_ASSET",
                "name": "其他流動資產",
                "note": "記錄其他流動資產的餘額異動"
            }
            """.formatted(accountClassId);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(updateRequest)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id")
                .value(chartOfAccountId.longValue()))
            .andExpect(jsonPath("$.code").value("CUSTOM_ASSET"))
            .andExpect(jsonPath("$.accountClassCode").value("ASSET"))
            .andExpect(jsonPath("$.name").value("其他流動資產"))
            .andExpect(jsonPath("$.note")
                .value("記錄其他流動資產的餘額異動"))
            .andExpect(jsonPath("$.system").value(false))
            .andExpect(jsonPath("$.active").value(true));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, note, account_class_id
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId.longValue()))
            .containsEntry("code", "CUSTOM_ASSET")
            .containsEntry("name", "其他流動資產")
            .containsEntry("note", "記錄其他流動資產的餘額異動")
            .containsEntry("account_class_id", accountClassId);

        assertThat(jdbcTemplate.queryForObject("""
            SELECT chart_of_account_id
            FROM accounts
            WHERE id = ?
            """, Long.class, accountId))
            .isEqualTo(chartOfAccountId.longValue());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "CHANGE_CODE",
        "CHANGE_ACCOUNT_CLASS"
    })
    void rejectsChangingChartOfAccountReferencedByTransactionEntry(
        String scenario
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "分錄引用科目保護測試"
        );

        Long assetAccountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes WHERE code = 'ASSET'
            """, Long.class);

        Long expenseAccountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes WHERE code = 'EXPENSE'
            """, Long.class);

        Long cashChartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CASH_ON_HAND'
            """, Long.class, workspaceId);

        Long accountId = createAccountReferencingChartOfAccount(
            workspaceId, cashChartOfAccountId
        );

        // 建立另一個自訂科目，供分錄引用。
        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_ASSET', '自訂資產科目', FALSE, TRUE
            )
            """, workspaceId, assetAccountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_ASSET'
            """, Long.class, workspaceId);

        createTransactionEntryReferencingChartOfAccount(
            accountId, chartOfAccountId
        );

        // 確認目標科目沒有被帳戶直接引用。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM accounts
            WHERE chart_of_account_id = ?
            """, Long.class, chartOfAccountId))
            .isZero();

        String code = "CUSTOM_ASSET";
        Long accountClassId = assetAccountClassId;

        switch (scenario) {
            case "CHANGE_CODE" ->
                code = "NEW_CUSTOM_ASSET";

            case "CHANGE_ACCOUNT_CLASS" ->
                accountClassId = expenseAccountClassId;

            default -> throw new IllegalArgumentException(
                "未知的測試情境：" + scenario
            );
        }

        String updateRequest = """
            {
                "accountClassId": %d,
                "code": "%s",
                "name": "不應被修改的名稱"
            }
            """.formatted(accountClassId, code);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(updateRequest)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_IN_USE"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, account_class_id
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("code", "CUSTOM_ASSET")
            .containsEntry("name", "自訂資產科目")
            .containsEntry("account_class_id", assetAccountClassId);
    }

    @Test
    void rejectsChartOfAccountUpdateWithoutUpdatePermission()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_READ"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "無會計科目修改權限測試"
        );

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, Long.class, workspaceId);

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "GENERAL_EXPENSE",
                "name": "不應被修改的名稱",
                "note": "不應被修改的備註"
            }
            """.formatted(accountClassId);

        entityManager.flush();
        entityManager.clear();

        // 有查詢權限，可以正常讀取科目。
        mockMvc.perform(
                get(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(7));

        // 沒有修改權限，因此必須拒絕。
        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code")
                .value("WORKSPACE_PERMISSION_DENIED"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, note, account_class_id
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("code", "GENERAL_EXPENSE")
            .containsEntry("name", "一般費用")
            .containsEntry("note", "記錄一般性費用支出")
            .containsEntry("account_class_id", accountClassId);
    }

    @Test
    void rejectsUpdatingChartOfAccountFromWrongWorkspace()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long firstWorkspaceId = createWorkspace(
            authorization, "第一個修改測試工作區"
        );

        Long secondWorkspaceId = createWorkspace(
            authorization, "第二個修改測試工作區"
        );

        Long secondChartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, Long.class, secondWorkspaceId);

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "GENERAL_EXPENSE",
                "name": "修改後的一般費用",
                "note": "修改後的備註"
            }
            """.formatted(accountClassId);

        entityManager.flush();
        entityManager.clear();

        // 使用第一個工作區 ID，搭配第二個工作區的科目 ID。
        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    firstWorkspaceId, secondChartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_NOT_FOUND"));

        assertThat(jdbcTemplate.queryForObject("""
            SELECT name
            FROM chart_of_accounts
            WHERE id = ?
            """, String.class, secondChartOfAccountId))
            .isEqualTo("一般費用");

        // 使用正確的工作區 ID，應該可以正常修改。
        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    secondWorkspaceId, secondChartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.workspaceId").value(secondWorkspaceId))
            .andExpect(jsonPath("$.name").value("修改後的一般費用"));

        entityManager.flush();
        entityManager.clear();

        // 第一個工作區的同代碼科目不得受到影響。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT name
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, String.class, firstWorkspaceId))
            .isEqualTo("一般費用");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "NULL_ACCOUNT_CLASS_ID",
        "INVALID_ACCOUNT_CLASS_ID",
        "BLANK_CODE",
        "INVALID_CODE_FORMAT",
        "CODE_TOO_LONG",
        "BLANK_NAME",
        "NAME_TOO_LONG",
        "NOTE_TOO_LONG"
    })
    void rejectsChartOfAccountUpdateWithInvalidRequest(
        String scenario
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目修改欄位驗證測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        // 建立尚未被引用的自訂科目。
        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, note, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用',
                '原本的備註', FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, workspaceId);

        var requestBody = new java.util.HashMap<String, Object>();

        requestBody.put("accountClassId", accountClassId);
        requestBody.put("code", "CUSTOM_EXPENSE");
        requestBody.put("name", "修改後的費用");
        requestBody.put("note", "修改後的備註");

        switch (scenario) {
            case "NULL_ACCOUNT_CLASS_ID" ->
                requestBody.put("accountClassId", null);

            case "INVALID_ACCOUNT_CLASS_ID" ->
                requestBody.put("accountClassId", 0);

            case "BLANK_CODE" ->
                requestBody.put("code", " ");

            case "INVALID_CODE_FORMAT" ->
                requestBody.put("code", "CUSTOM-EXPENSE");

            case "CODE_TOO_LONG" ->
                requestBody.put("code", "A".repeat(51));

            case "BLANK_NAME" ->
                requestBody.put("name", " ");

            case "NAME_TOO_LONG" ->
                requestBody.put("name", "費".repeat(101));

            case "NOTE_TOO_LONG" ->
                requestBody.put("note", "備".repeat(256));

            default -> throw new IllegalArgumentException(
                "未知的測試情境：" + scenario
            );
        }

        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(JsonPath.parse(requestBody).jsonString())
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT account_class_id, code, name, note,
                is_system, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("account_class_id", accountClassId)
            .containsEntry("code", "CUSTOM_EXPENSE")
            .containsEntry("name", "自訂費用")
            .containsEntry("note", "原本的備註")
            .containsEntry("is_system", false)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsUpdatingDeletedChartOfAccount()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "已刪除會計科目修改測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, note,
                is_system, is_active, deleted_date
            )
            VALUES (
                ?, ?, 'DELETED_EXPENSE', '已刪除費用科目',
                '原本的備註', FALSE, FALSE, CURRENT_TIMESTAMP
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'DELETED_EXPENSE'
            """, Long.class, workspaceId);

        String requestBody = """
            {
                "accountClassId": %d,
                "code": "DELETED_EXPENSE",
                "name": "不應被修改的名稱",
                "note": "不應被修改的備註"
            }
            """.formatted(accountClassId);

        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_NOT_FOUND"));

        entityManager.flush();
        entityManager.clear();

        var unchangedChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT code, name, note, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId);

        assertThat(unchangedChartOfAccount)
            .containsEntry("code", "DELETED_EXPENSE")
            .containsEntry("name", "已刪除費用科目")
            .containsEntry("note", "原本的備註")
            .containsEntry("is_active", false);

        assertThat(unchangedChartOfAccount.get("deleted_date"))
            .isNotNull();
    }

    @Test
    void deactivatesAndReactivatesCustomChartOfAccount()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目狀態變更測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        String createRequest = """
            {
                "accountClassId": %d,
                "code": "ADVERTISING_EXPENSE",
                "name": "廣告費"
            }
            """.formatted(accountClassId);

        String response = mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(createRequest)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.active").value(true))
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number chartOfAccountId = JsonPath.read(response, "$.id");

        String statusPath = PATH + "/{chartOfAccountId}/status";

        // 停用會計科目。
        mockMvc.perform(
                patch(statusPath, workspaceId, chartOfAccountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": false
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.active").value(false))
            .andExpect(jsonPath("$.system").value(false));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId.longValue()))
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);

        // 恢復啟用會計科目。
        mockMvc.perform(
                patch(statusPath, workspaceId, chartOfAccountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": true
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id")
                .value(chartOfAccountId.longValue()))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.system").value(false));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId.longValue()))
            .containsEntry("code", "ADVERTISING_EXPENSE")
            .containsEntry("name", "廣告費")
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);

        var changeTypeCodes = jdbcTemplate.queryForList("""
            SELECT ct.code
            FROM chart_of_account_change_logs cl
            JOIN chart_of_account_change_types ct
                ON ct.id = cl.chart_of_account_change_type_id
            WHERE cl.chart_of_account_id = ?
            ORDER BY cl.id ASC
            """, String.class, chartOfAccountId.longValue());

        assertThat(changeTypeCodes).containsExactly(
            "CREATED",
            "DEACTIVATED",
            "REACTIVATED"
        );

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM users
            WHERE email = 'test@example.com'
            """, Long.class);

        var statusChangeLogs = jdbcTemplate.queryForList("""
            SELECT ct.code AS change_type_code,
                cl.changed_by_user_id,
                cl.previous_account_class_id,
                cl.new_account_class_id,
                cl.previous_code,
                cl.new_code,
                cl.previous_name,
                cl.new_name,
                cl.previous_note,
                cl.new_note,
                cl.previous_is_active,
                cl.new_is_active,
                cl.previous_deleted_date,
                cl.new_deleted_date
            FROM chart_of_account_change_logs cl
            JOIN chart_of_account_change_types ct
                ON ct.id = cl.chart_of_account_change_type_id
            WHERE cl.chart_of_account_id = ?
            AND ct.code IN ('DEACTIVATED', 'REACTIVATED')
            ORDER BY cl.id ASC
            """, chartOfAccountId.longValue());

        assertThat(statusChangeLogs).hasSize(2);

        assertThat(statusChangeLogs.get(0))
            .containsEntry("change_type_code", "DEACTIVATED")
            .containsEntry("changed_by_user_id", userId)
            .containsEntry("previous_is_active", true)
            .containsEntry("new_is_active", false);

        assertThat(statusChangeLogs.get(1))
            .containsEntry("change_type_code", "REACTIVATED")
            .containsEntry("changed_by_user_id", userId)
            .containsEntry("previous_is_active", false)
            .containsEntry("new_is_active", true);

        // 除了啟用狀態，其他科目定義皆保持不變。
        for (var statusChangeLog : statusChangeLogs) {

            assertThat(statusChangeLog)
                .containsEntry("previous_account_class_id", accountClassId)
                .containsEntry("new_account_class_id", accountClassId)
                .containsEntry("previous_code", "ADVERTISING_EXPENSE")
                .containsEntry("new_code", "ADVERTISING_EXPENSE")
                .containsEntry("previous_name", "廣告費")
                .containsEntry("new_name", "廣告費")
                .containsEntry("previous_note", null)
                .containsEntry("new_note", null)
                .containsEntry("previous_deleted_date", null)
                .containsEntry("new_deleted_date", null);
        }
    }

    @Test
    void rejectsDeactivatingSystemChartOfAccount()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "系統會計科目停用保護測試"
        );

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'OPENING_BALANCE_EQUITY'
            """, Long.class, workspaceId);

        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": false
                        }
                        """)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("SYSTEM_CHART_OF_ACCOUNT_CANNOT_BE_DEACTIVATED"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, is_system, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("code", "OPENING_BALANCE_EQUITY")
            .containsEntry("is_system", true)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsDeactivatingChartOfAccountReferencedByActiveAccount()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "啟用帳戶引用科目停用測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'ASSET'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_ASSET', '自訂資產科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_ASSET'
            """, Long.class, workspaceId);

        Long accountId = createAccountReferencingChartOfAccount(
            workspaceId, chartOfAccountId
        );

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": false
                        }
                        """)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_HAS_ACTIVE_ACCOUNTS"));

        entityManager.flush();
        entityManager.clear();

        // 會計科目仍然啟用。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, is_system, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("is_active", true)
            .containsEntry("is_system", false)
            .containsEntry("deleted_date", null);

        // 原帳戶的狀態及科目關聯也沒有受到影響。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT chart_of_account_id, is_active, deleted_date
            FROM accounts
            WHERE id = ?
            """, accountId))
            .containsEntry("chart_of_account_id", chartOfAccountId)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void deactivatesChartOfAccountReferencedOnlyByInactiveAccount()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "停用帳戶引用科目測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'ASSET'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_ASSET', '自訂資產科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_ASSET'
            """, Long.class, workspaceId);

        Long accountId = createAccountReferencingChartOfAccount(
            workspaceId, chartOfAccountId
        );

        // 模擬帳戶已停用，但未刪除。
        int updatedAccountCount = jdbcTemplate.update("""
            UPDATE accounts
            SET is_active = FALSE
            WHERE id = ?
            """, accountId);

        assertThat(updatedAccountCount).isEqualTo(1);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": false
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.active").value(false))
            .andExpect(jsonPath("$.system").value(false));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, is_system, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("is_active", false)
            .containsEntry("is_system", false)
            .containsEntry("deleted_date", null);

        // 確認帳戶與科目的歷史關聯完整保留。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT chart_of_account_id, is_active, deleted_date
            FROM accounts
            WHERE id = ?
            """, accountId))
            .containsEntry("chart_of_account_id", chartOfAccountId)
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);
    }

    @Test
    void deactivatesChartOfAccountReferencedByTransactionEntry()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "交易分錄引用科目停用測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'ASSET'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_ASSET', '自訂資產科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_ASSET'
            """, Long.class, workspaceId);

        Long cashChartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CASH_ON_HAND'
            """, Long.class, workspaceId);

        Long accountId = createAccountReferencingChartOfAccount(
            workspaceId, cashChartOfAccountId
        );

        createTransactionEntryReferencingChartOfAccount(
            accountId, chartOfAccountId
        );

        Long transactionEntryId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM transaction_entries
            WHERE chart_of_account_id = ?
            """, Long.class, chartOfAccountId);

        // 保存停用前的分錄資料，供後續完整比對。
        var originalTransactionEntry = jdbcTemplate.queryForMap("""
            SELECT journal_entry_id, account_id,
                chart_of_account_id, debit_amount,
                credit_amount, deleted_date
            FROM transaction_entries
            WHERE id = ?
            """, transactionEntryId);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": false
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.active").value(false));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);

        // 確認原有分錄完全沒有受到科目停用影響。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT journal_entry_id, account_id,
                chart_of_account_id, debit_amount,
                credit_amount, deleted_date
            FROM transaction_entries
            WHERE id = ?
            """, transactionEntryId))
            .isEqualTo(originalTransactionEntry);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "INACTIVE",
        "DELETED"
    })
    void rejectsReactivatingChartOfAccountWithUnavailableAccountClass(
        String scenario
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "無效科目類別恢復啟用測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用科目',
                FALSE, FALSE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, workspaceId);

        int updatedCount = switch (scenario) {

            case "INACTIVE" -> jdbcTemplate.update("""
                UPDATE account_classes
                SET is_active = FALSE
                WHERE id = ?
                """, accountClassId);

            case "DELETED" -> jdbcTemplate.update("""
                UPDATE account_classes
                SET deleted_date = CURRENT_TIMESTAMP
                WHERE id = ?
                """, accountClassId);

            default -> throw new IllegalArgumentException(
                "未知的測試情境：" + scenario
            );
        };

        assertThat(updatedCount).isEqualTo(1);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": true
                        }
                        """)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("ACCOUNT_CLASS_UNAVAILABLE"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT account_class_id, is_active,
                is_system, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("account_class_id", accountClassId)
            .containsEntry("is_active", false)
            .containsEntry("is_system", false)
            .containsEntry("deleted_date", null);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void returnsChartOfAccountWithoutChangesWhenStatusIsUnchanged(
        boolean active
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目重複狀態測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active,
                created_date, updated_date
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用科目',
                FALSE, ?,
                '2026-01-01 00:00:00',
                '2026-01-01 00:00:00'
            )
            """, workspaceId, accountClassId, active);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, workspaceId);

        var originalChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT code, name, is_active,
                created_date, updated_date, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId);

        String requestBody = """
            {
                "active": %s
            }
            """.formatted(active);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(chartOfAccountId))
            .andExpect(jsonPath("$.active").value(active));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, is_active,
                created_date, updated_date, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .isEqualTo(originalChartOfAccount);

        // 相同狀態的請求不得產生新的異動歷程。
        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_change_logs
            WHERE chart_of_account_id = ?
            """, Long.class, chartOfAccountId);

        assertThat(changeLogCount).isZero();
    }

    @Test
    void rejectsChartOfAccountStatusUpdateWithoutStatusPermission()
        throws Exception {

        // 只授予一般修改權限。
        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "無會計科目狀態變更權限測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, workspaceId);

        // 確認具有一般資料修改權限。
        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "accountClassId": %d,
                            "code": "CUSTOM_EXPENSE",
                            "name": "修改後的自訂費用"
                        }
                        """.formatted(accountClassId))
            )
            .andExpect(status().isOk());

        // 但沒有狀態變更權限，因此不能停用。
        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": false
                        }
                        """)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code")
                .value("WORKSPACE_PERMISSION_DENIED"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT name, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("name", "修改後的自訂費用")
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsChartOfAccountStatusUpdateFromWrongWorkspace()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long firstWorkspaceId = createWorkspace(
            authorization, "第一個狀態測試工作區"
        );

        Long secondWorkspaceId = createWorkspace(
            authorization, "第二個狀態測試工作區"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        // 在第二個工作區建立自訂科目。
        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用科目',
                FALSE, TRUE
            )
            """, secondWorkspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, secondWorkspaceId);

        String requestBody = """
            {
                "active": false
            }
            """;

        entityManager.flush();
        entityManager.clear();

        // 使用錯誤的工作區 ID。
        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    firstWorkspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_NOT_FOUND"));

        // 確認科目仍然啟用。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT is_active
            FROM chart_of_accounts
            WHERE id = ?
            """, Boolean.class, chartOfAccountId))
            .isTrue();

        // 使用正確的工作區 ID，允許停用。
        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    secondWorkspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.workspaceId").value(secondWorkspaceId))
            .andExpect(jsonPath("$.active").value(false));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT workspace_id, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("workspace_id", secondWorkspaceId)
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "{}",
        "{\"active\":null}"
    })
    void rejectsChartOfAccountStatusUpdateWithoutActive(
        String requestBody
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目狀態欄位驗證測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, workspaceId);

        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.fieldErrors[*].field").value(
                org.hamcrest.Matchers.hasItem("active")
            ));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsReactivatingDeletedChartOfAccount()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "已刪除科目恢復啟用測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system,
                is_active, deleted_date
            )
            VALUES (
                ?, ?, 'DELETED_EXPENSE', '已刪除費用科目',
                FALSE, FALSE, CURRENT_TIMESTAMP
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'DELETED_EXPENSE'
            """, Long.class, workspaceId);

        var originalChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId);

        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": true
                        }
                        """)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_NOT_FOUND"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .isEqualTo(originalChartOfAccount);
    }

    @Test
    void softDeletesInactiveUnusedCustomChartOfAccount()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_DELETE"
        );

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_READ"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目軟刪除測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用科目',
                FALSE, FALSE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, workspaceId);

        mockMvc.perform(
                delete(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();
        entityManager.clear();

        var deletedChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT workspace_id, account_class_id,
                code, name, is_system, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId);

        assertThat(deletedChartOfAccount)
            .containsEntry("workspace_id", workspaceId)
            .containsEntry("account_class_id", accountClassId)
            .containsEntry("code", "CUSTOM_EXPENSE")
            .containsEntry("name", "自訂費用科目")
            .containsEntry("is_system", false)
            .containsEntry("is_active", false);

        assertThat(deletedChartOfAccount.get("deleted_date"))
            .isNotNull();

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM users
            WHERE email = 'test@example.com'
            """, Long.class);

        var changeLog = jdbcTemplate.queryForMap("""
            SELECT ct.code AS change_type_code,
                cl.changed_by_user_id,
                cl.previous_account_class_id,
                cl.new_account_class_id,
                cl.previous_code,
                cl.new_code,
                cl.previous_name,
                cl.new_name,
                cl.previous_note,
                cl.new_note,
                cl.previous_is_active,
                cl.new_is_active,
                cl.previous_deleted_date,
                cl.new_deleted_date,
                cl.changed_date
            FROM chart_of_account_change_logs cl
            JOIN chart_of_account_change_types ct
                ON ct.id = cl.chart_of_account_change_type_id
            WHERE cl.chart_of_account_id = ?
            AND ct.code = 'DELETED'
            """, chartOfAccountId);

        assertThat(changeLog)
            .containsEntry("change_type_code", "DELETED")
            .containsEntry("changed_by_user_id", userId)
            .containsEntry("previous_account_class_id", accountClassId)
            .containsEntry("new_account_class_id", accountClassId)
            .containsEntry("previous_code", "CUSTOM_EXPENSE")
            .containsEntry("new_code", "CUSTOM_EXPENSE")
            .containsEntry("previous_name", "自訂費用科目")
            .containsEntry("new_name", "自訂費用科目")
            .containsEntry("previous_note", null)
            .containsEntry("new_note", null)
            .containsEntry("previous_is_active", false)
            .containsEntry("new_is_active", false)
            .containsEntry("previous_deleted_date", null)
            .containsEntry(
                "new_deleted_date",
                deletedChartOfAccount.get("deleted_date")
            );

        assertThat(changeLog.get("changed_date"))
            .isNotNull();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_change_logs
            WHERE chart_of_account_id = ?
            """, Long.class, chartOfAccountId))
            .isEqualTo(1L);

        // 軟刪除後，不再出現在一般科目列表。
        mockMvc.perform(
                get(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(7))
            .andExpect(jsonPath("$[*].code").value(
                org.hamcrest.Matchers.not(
                    org.hamcrest.Matchers.hasItem("CUSTOM_EXPENSE")
                )
            ));
    }

    @Test
    void rejectsDeletingSystemChartOfAccount()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_DELETE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "系統會計科目刪除保護測試"
        );

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'OPENING_BALANCE_EQUITY'
            """, Long.class, workspaceId);

        mockMvc.perform(
                delete(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("SYSTEM_CHART_OF_ACCOUNT_CANNOT_BE_DELETED"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, is_system,
                is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("code", "OPENING_BALANCE_EQUITY")
            .containsEntry("name", "期初餘額權益")
            .containsEntry("is_system", true)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsDeletingActiveCustomChartOfAccount()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_DELETE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "啟用科目刪除保護測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, workspaceId);

        mockMvc.perform(
                delete(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_MUST_BE_INACTIVE"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, is_system,
                is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("code", "CUSTOM_EXPENSE")
            .containsEntry("name", "自訂費用科目")
            .containsEntry("is_system", false)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsDeletingChartOfAccountReferencedByHistoricalAccount(
        boolean deleted
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_DELETE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "歷史帳戶引用科目刪除測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'ASSET'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_ASSET', '自訂資產科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_ASSET'
            """, Long.class, workspaceId);

        Long accountId = createAccountReferencingChartOfAccount(
            workspaceId, chartOfAccountId
        );

        // 模擬已停用或已軟刪除的帳戶。
        jdbcTemplate.update("""
            UPDATE accounts
            SET is_active = FALSE,
                deleted_date =
                    CASE WHEN ?
                        THEN CURRENT_TIMESTAMP
                        ELSE NULL
                    END
            WHERE id = ?
            """, deleted, accountId);

        // 將會計科目停用，符合刪除的前置條件。
        jdbcTemplate.update("""
            UPDATE chart_of_accounts
            SET is_active = FALSE
            WHERE id = ?
            """, chartOfAccountId);

        entityManager.flush();
        entityManager.clear();

        var originalAccount = jdbcTemplate.queryForMap("""
            SELECT chart_of_account_id, is_active, deleted_date
            FROM accounts
            WHERE id = ?
            """, accountId);

        mockMvc.perform(
                delete(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_IN_USE"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);

        // 原帳戶及科目關聯保持不變。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT chart_of_account_id, is_active, deleted_date
            FROM accounts
            WHERE id = ?
            """, accountId))
            .isEqualTo(originalAccount);
    }

    @Test
    void rejectsDeletingChartOfAccountReferencedByTransactionEntry()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_DELETE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "交易分錄引用科目刪除測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'ASSET'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_ASSET', '自訂資產科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_ASSET'
            """, Long.class, workspaceId);

        Long cashChartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CASH_ON_HAND'
            """, Long.class, workspaceId);

        Long accountId = createAccountReferencingChartOfAccount(
            workspaceId, cashChartOfAccountId
        );

        createTransactionEntryReferencingChartOfAccount(
            accountId, chartOfAccountId
        );

        // 確認目標科目沒有被帳戶直接引用。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM accounts
            WHERE chart_of_account_id = ?
            """, Long.class, chartOfAccountId))
            .isZero();

        jdbcTemplate.update("""
            UPDATE chart_of_accounts
            SET is_active = FALSE
            WHERE id = ?
            """, chartOfAccountId);

        Long transactionEntryId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM transaction_entries
            WHERE chart_of_account_id = ?
            """, Long.class, chartOfAccountId);

        var originalTransactionEntry = jdbcTemplate.queryForMap("""
            SELECT journal_entry_id, account_id,
                chart_of_account_id, debit_amount,
                credit_amount, deleted_date
            FROM transaction_entries
            WHERE id = ?
            """, transactionEntryId);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                delete(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_IN_USE"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);

        // 確認原本的分錄及引用關係完全沒有受到影響。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT journal_entry_id, account_id,
                chart_of_account_id, debit_amount,
                credit_amount, deleted_date
            FROM transaction_entries
            WHERE id = ?
            """, transactionEntryId))
            .isEqualTo(originalTransactionEntry);
    }

    @Test
    void rejectsChartOfAccountDeletionWithoutDeletePermission()
        throws Exception {

        // 只授予狀態變更權限，不授予刪除權限。
        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "無會計科目刪除權限測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, workspaceId);

        // 具有狀態變更權限，因此可以正常停用。
        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": false
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.active").value(false));

        // 沒有刪除權限，因此不能進行軟刪除。
        mockMvc.perform(
                delete(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code")
                .value("WORKSPACE_PERMISSION_DENIED"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("code", "CUSTOM_EXPENSE")
            .containsEntry("name", "自訂費用科目")
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsChartOfAccountDeletionFromWrongWorkspace()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_DELETE"
        );

        String authorization = "Bearer " + login();

        Long firstWorkspaceId = createWorkspace(
            authorization, "第一個刪除測試工作區"
        );

        Long secondWorkspaceId = createWorkspace(
            authorization, "第二個刪除測試工作區"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        // 在第二個工作區建立符合刪除條件的科目。
        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用科目',
                FALSE, FALSE
            )
            """, secondWorkspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, secondWorkspaceId);

        // 使用錯誤的工作區 ID，必須拒絕刪除。
        mockMvc.perform(
                delete(PATH + "/{chartOfAccountId}",
                    firstWorkspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_NOT_FOUND"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT workspace_id, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("workspace_id", secondWorkspaceId)
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);

        // 使用正確的工作區 ID，允許軟刪除。
        mockMvc.perform(
                delete(PATH + "/{chartOfAccountId}",
                    secondWorkspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();
        entityManager.clear();

        var deletedChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT workspace_id, is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId);

        assertThat(deletedChartOfAccount)
            .containsEntry("workspace_id", secondWorkspaceId)
            .containsEntry("is_active", false);

        assertThat(deletedChartOfAccount.get("deleted_date"))
            .isNotNull();
    }

    @Test
    void rejectsRepeatedChartOfAccountDeletion()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_DELETE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目重複刪除測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_EXPENSE', '自訂費用科目',
                FALSE, FALSE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_EXPENSE'
            """, Long.class, workspaceId);

        // 第一次刪除成功。
        mockMvc.perform(
                delete(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();
        entityManager.clear();

        var originalDeletedChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT code, name, is_active,
                deleted_date, updated_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId);

        assertThat(originalDeletedChartOfAccount.get("deleted_date"))
            .isNotNull();

        // 第二次刪除必須被拒絕。
        mockMvc.perform(
                delete(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_NOT_FOUND"));

        entityManager.flush();
        entityManager.clear();

        // 確認第二次刪除沒有異動任何資料。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, is_active,
                deleted_date, updated_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .isEqualTo(originalDeletedChartOfAccount);
    }

    @Test
    void rejectsAccountActivationWhenChartOfAccountIsInactive()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        // 建立帳戶狀態管理權限定義。
        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (
                code, name, is_active
            )
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id,
                code, name, is_active
            )
            SELECT id, 'ACCOUNT_STATUS_UPDATE',
                '變更帳戶啟用狀態', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        grantWorkspacePermission(
            "OWNER", "ACCOUNT_STATUS_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "帳戶恢復啟用保護測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'ASSET'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'CUSTOM_ASSET', '自訂資產科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'CUSTOM_ASSET'
            """, Long.class, workspaceId);

        Long accountId = createAccountReferencingChartOfAccount(
            workspaceId, chartOfAccountId
        );

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT ledger_id FROM accounts
            WHERE id = ?
            """, Long.class, accountId);

        String accountPath =
            "/api/v1/workspaces/{workspaceId}/ledgers/{ledgerId}/accounts/{accountId}";

        // 先停用帳戶。
        mockMvc.perform(
                post(accountPath + "/deactivate",
                    workspaceId, ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        // 再停用會計科目。
        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": false
                        }
                        """)
            )
            .andExpect(status().isOk());

        // 科目仍然停用，帳戶不得恢復啟用。
        mockMvc.perform(
                post(accountPath + "/activate",
                    workspaceId, ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_UNAVAILABLE"));

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT is_active FROM accounts
            WHERE id = ?
            """, Boolean.class, accountId))
            .isFalse();

        // 恢復啟用會計科目。
        mockMvc.perform(
                patch(PATH + "/{chartOfAccountId}/status",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "active": true
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.active").value(true));

        // 此時帳戶可以正常恢復啟用。
        mockMvc.perform(
                post(accountPath + "/activate",
                    workspaceId, ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();
        entityManager.clear();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT chart_of_account_id, is_active, deleted_date
            FROM accounts
            WHERE id = ?
            """, accountId))
            .containsEntry("chart_of_account_id", chartOfAccountId)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void doesNotRecordChartOfAccountUpdateWhenValuesAreUnchanged()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目無異動測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, Long.class, workspaceId);

        entityManager.flush();
        entityManager.clear();

        var originalChartOfAccount = jdbcTemplate.queryForMap("""
            SELECT account_class_id, code, name, note,
                is_active, updated_date, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId);

        String updateRequest = """
            {
                "accountClassId": %d,
                "code": "general_expense",
                "name": " 一般費用 ",
                "note": " 記錄一般性費用支出 "
            }
            """.formatted(accountClassId);

        mockMvc.perform(
                put(PATH + "/{chartOfAccountId}",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(updateRequest)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.code").value("GENERAL_EXPENSE"))
            .andExpect(jsonPath("$.name").value("一般費用"));

        entityManager.flush();
        entityManager.clear();

        // 確認資料本身沒有異動。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT account_class_id, code, name, note,
                is_active, updated_date, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .isEqualTo(originalChartOfAccount);

        // 確認沒有新增 UPDATED 異動歷程。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_change_logs cl
            JOIN chart_of_account_change_types ct
                ON ct.id = cl.chart_of_account_change_type_id
            WHERE cl.chart_of_account_id = ?
            AND ct.code = 'UPDATED'
            """, Long.class, chartOfAccountId))
            .isZero();

        // 只保留原本的 INITIALIZED 異動歷程。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_change_logs
            WHERE chart_of_account_id = ?
            """, Long.class, chartOfAccountId))
            .isEqualTo(1L);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "UPDATE",
        "DEACTIVATE",
        "DELETE"
    })
    void doesNotRecordRejectedChartOfAccountChanges(
        String scenario
    ) throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_DELETE"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目異動拒絕稽核測試"
        );

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, Long.class, workspaceId);

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        entityManager.flush();
        entityManager.clear();

        switch (scenario) {

            case "UPDATE" -> mockMvc.perform(
                    put(PATH + "/{chartOfAccountId}",
                        workspaceId, chartOfAccountId)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "accountClassId": %d,
                                "code": "NEW_GENERAL_EXPENSE",
                                "name": "不應修改的名稱"
                            }
                            """.formatted(accountClassId))
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                    .value("SYSTEM_CHART_OF_ACCOUNT_IMMUTABLE"));

            case "DEACTIVATE" -> mockMvc.perform(
                    patch(PATH + "/{chartOfAccountId}/status",
                        workspaceId, chartOfAccountId)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "active": false
                            }
                            """)
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                    .value("SYSTEM_CHART_OF_ACCOUNT_CANNOT_BE_DEACTIVATED"));

            case "DELETE" -> mockMvc.perform(
                    delete(PATH + "/{chartOfAccountId}",
                        workspaceId, chartOfAccountId)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                    .value("SYSTEM_CHART_OF_ACCOUNT_CANNOT_BE_DELETED"));

            default -> throw new IllegalArgumentException(
                "未知的測試情境：" + scenario
            );
        }

        entityManager.flush();
        entityManager.clear();

        var changeTypeCodes = jdbcTemplate.queryForList("""
            SELECT ct.code
            FROM chart_of_account_change_logs cl
            JOIN chart_of_account_change_types ct
                ON ct.id = cl.chart_of_account_change_type_id
            WHERE cl.chart_of_account_id = ?
            ORDER BY cl.id ASC
            """, String.class, chartOfAccountId);

        assertThat(changeTypeCodes)
            .containsExactly("INITIALIZED");

        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, is_system,
                is_active, deleted_date
            FROM chart_of_accounts
            WHERE id = ?
            """, chartOfAccountId))
            .containsEntry("code", "GENERAL_EXPENSE")
            .containsEntry("name", "一般費用")
            .containsEntry("is_system", true)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void returnsInitializedChartOfAccountChangeHistory()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目初始化歷程查詢測試"
        );

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, Long.class, workspaceId);

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id FROM users
            WHERE email = 'test@example.com'
            """, Long.class);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                get(PATH + "/{chartOfAccountId}/history",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").isNumber())
            .andExpect(jsonPath("$[0].chartOfAccountId")
                .value(chartOfAccountId))
            .andExpect(jsonPath("$[0].changeTypeCode")
                .value("INITIALIZED"))
            .andExpect(jsonPath("$[0].changedByUserId")
                .value(userId))
            .andExpect(jsonPath("$[0].previous")
                .value(org.hamcrest.Matchers.nullValue()))
            .andExpect(jsonPath("$[0].current.accountClassCode")
                .value("EXPENSE"))
            .andExpect(jsonPath("$[0].current.code")
                .value("GENERAL_EXPENSE"))
            .andExpect(jsonPath("$[0].current.name")
                .value("一般費用"))
            .andExpect(jsonPath("$[0].current.active").value(true))
            .andExpect(jsonPath("$[0].changedDate").isNotEmpty());
    }

    @Test
    void returnsCompleteChartOfAccountChangeHistory()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CREATE"
        );
        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_UPDATE"
        );
        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );
        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_DELETE"
        );
        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "會計科目完整異動歷程測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        // 建立科目。
        String response = mockMvc.perform(
                post(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "accountClassId": %d,
                            "code": "ADVERTISING_EXPENSE",
                            "name": "廣告費"
                        }
                        """.formatted(accountClassId))
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number chartOfAccountId = JsonPath.read(response, "$.id");

        String detailPath = PATH + "/{chartOfAccountId}";
        String statusPath = detailPath + "/status";
        String historyPath = detailPath + "/history";

        // 修改科目。
        mockMvc.perform(
                put(detailPath, workspaceId, chartOfAccountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "accountClassId": %d,
                            "code": "ADVERTISING_EXPENSE",
                            "name": "廣告與行銷費"
                        }
                        """.formatted(accountClassId))
            )
            .andExpect(status().isOk());

        // 依序停用、恢復啟用、再次停用。
        for (boolean active : new boolean[]{false, true, false}) {

            mockMvc.perform(
                    patch(statusPath,
                        workspaceId, chartOfAccountId.longValue())
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                            {
                                "active": %s
                            }
                            """.formatted(active))
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(active));
        }

        // 軟刪除科目。
        mockMvc.perform(
                delete(detailPath,
                    workspaceId, chartOfAccountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();
        entityManager.clear();

        // 即使科目已軟刪除，仍然可以查看完整歷程。
        mockMvc.perform(
                get(historyPath,
                    workspaceId, chartOfAccountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(6))
            .andExpect(jsonPath("$[*].changeTypeCode").value(
                org.hamcrest.Matchers.contains(
                    "DELETED",
                    "DEACTIVATED",
                    "REACTIVATED",
                    "DEACTIVATED",
                    "UPDATED",
                    "CREATED"
                )
            ))
            .andExpect(jsonPath("$[0].previous.deletedDate")
                .value(org.hamcrest.Matchers.nullValue()))
            .andExpect(jsonPath("$[0].current.deletedDate")
                .isNotEmpty())
            .andExpect(jsonPath("$[1].previous.active").value(true))
            .andExpect(jsonPath("$[1].current.active").value(false))
            .andExpect(jsonPath("$[2].previous.active").value(false))
            .andExpect(jsonPath("$[2].current.active").value(true))
            .andExpect(jsonPath("$[4].previous.name").value("廣告費"))
            .andExpect(jsonPath("$[4].current.name").value("廣告與行銷費"))
            .andExpect(jsonPath("$[5].previous")
                .value(org.hamcrest.Matchers.nullValue()))
            .andExpect(jsonPath("$[5].current.name").value("廣告費"));
    }

    @Test
    void rejectsChartOfAccountChangeHistoryWithoutReadPermission()
        throws Exception {

        // 只授予一般會計科目查詢權限。
        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_READ"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "無會計科目歷程查詢權限測試"
        );

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, Long.class, workspaceId);

        entityManager.flush();
        entityManager.clear();

        // 可以正常查看會計科目列表。
        mockMvc.perform(
                get(PATH, workspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(7));

        // 但不得查看會計科目異動歷程。
        mockMvc.perform(
                get(PATH + "/{chartOfAccountId}/history",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code")
                .value("WORKSPACE_PERMISSION_DENIED"));
    }

    @Test
    void rejectsChartOfAccountChangeHistoryWithoutAccessToken()
        throws Exception {

        mockMvc.perform(
                get(PATH + "/{chartOfAccountId}/history",
                    1L, 1L)
            )
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsChartOfAccountChangeHistoryFromWrongWorkspace()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + login();

        Long firstWorkspaceId = createWorkspace(
            authorization, "第一個科目歷程測試工作區"
        );

        Long secondWorkspaceId = createWorkspace(
            authorization, "第二個科目歷程測試工作區"
        );

        Long secondChartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, Long.class, secondWorkspaceId);

        entityManager.flush();
        entityManager.clear();

        String historyPath = PATH + "/{chartOfAccountId}/history";

        // 使用第一個工作區 ID，搭配第二個工作區的科目 ID。
        mockMvc.perform(
                get(historyPath,
                    firstWorkspaceId, secondChartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_NOT_FOUND"));

        // 使用正確的工作區與科目 ID。
        mockMvc.perform(
                get(historyPath,
                    secondWorkspaceId, secondChartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].chartOfAccountId")
                .value(secondChartOfAccountId))
            .andExpect(jsonPath("$[0].changeTypeCode")
                .value("INITIALIZED"));
    }

    @Test
    void returnsEmptyChartOfAccountChangeHistoryWhenNoLogsExist()
        throws Exception {

        grantWorkspacePermission(
            "OWNER", "CHART_OF_ACCOUNT_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + login();

        Long workspaceId = createWorkspace(
            authorization, "沒有會計科目異動歷程測試"
        );

        Long accountClassId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM account_classes
            WHERE code = 'EXPENSE'
            """, Long.class);

        // 模擬稽核功能實作前就已存在的科目。
        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id,
                code, name, is_system, is_active
            )
            VALUES (
                ?, ?, 'LEGACY_EXPENSE', '既有費用科目',
                FALSE, TRUE
            )
            """, workspaceId, accountClassId);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'LEGACY_EXPENSE'
            """, Long.class, workspaceId);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                get(PATH + "/{chartOfAccountId}/history",
                    workspaceId, chartOfAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray())
            .andExpect(jsonPath("$.length()").value(0));

        // 查詢本身不得產生任何異動歷程。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_change_logs
            WHERE chart_of_account_id = ?
            """, Long.class, chartOfAccountId))
            .isZero();
    }

    private String login() throws Exception {

        String response = mockMvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "email": "test@example.com",
                            "password": "Password123!"
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();

        return JsonPath.read(response, "$.accessToken");
    }

    private Long createWorkspace(
        String authorization,
        String name
    ) throws Exception {

        String response = mockMvc.perform(
                post("/api/v1/workspaces")
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                            "workspaceTypeCode": "PERSONAL",
                            "name": "%s"
                        }
                        """.formatted(name))
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        return workspaceId.longValue();
    }

    private void grantWorkspacePermission(
        String roleCode,
        String permissionCode
    ) {
        int insertedCount = jdbcTemplate.update("""
            INSERT INTO workspace_member_role_permissions (
                workspace_member_role_id,
                workspace_permission_id,
                is_active
            )
            SELECT r.id, p.id, TRUE
            FROM workspace_member_roles r
            CROSS JOIN workspace_permissions p
            WHERE r.code = ?
            AND p.code = ?
            """, roleCode, permissionCode);

        assertThat(insertedCount).isEqualTo(1);
    }

    private void insertChartOfAccountPermissions() {

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (
                code, name, is_active
            )
            VALUES (
                'CHART_OF_ACCOUNT',
                '會計科目管理',
                TRUE
            )
            """);

        int insertedCount = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id,
                code, name, is_active
            )
            SELECT wpt.id, fixture.code, fixture.name, TRUE
            FROM workspace_permission_types wpt
            CROSS JOIN (
                SELECT
                    'CHART_OF_ACCOUNT_READ' AS code,
                    '查看會計科目' AS name
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_CREATE', '建立會計科目'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_UPDATE', '修改會計科目'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_STATUS_UPDATE', '變更會計科目啟用狀態'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_DELETE', '軟刪除會計科目'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_CHANGE_LOG_READ',
                    '查看會計科目異動歷程'
            ) fixture
            WHERE wpt.code = 'CHART_OF_ACCOUNT'
            """);

        assertThat(insertedCount).isEqualTo(6);
    }

    private Long createAccountReferencingChartOfAccount(
        Long workspaceId,
        Long chartOfAccountId
    ) {
        jdbcTemplate.update("""
            INSERT INTO ledger_types (
                code, name, is_active, created_date, updated_date
            )
            SELECT
                'CASHFLOW', '收支帳', TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            WHERE NOT EXISTS (
                SELECT 1
                FROM ledger_types
                WHERE code = 'CASHFLOW'
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO currencies (
                code, name, is_fiat, is_crypto,
                created_date, updated_date
            )
            SELECT
                'TWD', '新台幣', TRUE, FALSE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            WHERE NOT EXISTS (
                SELECT 1
                FROM currencies
                WHERE code = 'TWD'
            )
            """);

        Long ledgerTypeId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledger_types
            WHERE code = 'CASHFLOW'
            """, Long.class);

        Long currencyId = jdbcTemplate.queryForObject("""
            SELECT id FROM currencies
            WHERE code = 'TWD'
            """, Long.class);

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id,
                ledger_type_id, base_currency_id,
                name, is_active, is_archived,
                created_date, updated_date
            )
            SELECT ?, id, ?, ?,
                '科目引用測試帳本', TRUE, FALSE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = 'test@example.com'
            """, workspaceId, ledgerTypeId, currencyId);

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers
            WHERE workspace_id = ?
            AND name = '科目引用測試帳本'
            """, Long.class, workspaceId);

        jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id,
                code, name, is_contra, is_active,
                created_date, updated_date
            )
            SELECT ?, account_class_id,
                'TEST_ACCOUNT_TYPE', '測試帳戶類型', FALSE, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM chart_of_accounts
            WHERE id = ?
            AND workspace_id = ?
            """, ledgerTypeId, chartOfAccountId, workspaceId);

        int insertedCount = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id,
                currency_id, name, current_balance, is_active,
                created_date, updated_date
            )
            SELECT ?, id, ?, ?,
                '引用測試帳戶', 0, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_types
            WHERE ledger_type_id = ?
            AND code = 'TEST_ACCOUNT_TYPE'
            """, ledgerId, chartOfAccountId, currencyId, ledgerTypeId);

        assertThat(insertedCount).isEqualTo(1);

        return jdbcTemplate.queryForObject("""
            SELECT id FROM accounts
            WHERE ledger_id = ?
            AND name = '引用測試帳戶'
            """, Long.class, ledgerId);
    }

    private void createTransactionEntryReferencingChartOfAccount(
        Long accountId,
        Long chartOfAccountId
    ) {
        jdbcTemplate.update("""
            INSERT INTO transaction_source_types (
                code, name, is_active, created_date, updated_date
            )
            VALUES (
                'MANUAL', '手動輸入', TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_sources (
                transaction_source_type_id,
                is_active, created_date, updated_date
            )
            SELECT id, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM transaction_source_types
            WHERE code = 'MANUAL'
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_statuses (
                code, name, is_active, created_date, updated_date
            )
            VALUES (
                'DRAFT', '草稿', TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            )
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_types (
                ledger_type_id, code, name, direction,
                affects_balance, is_active, created_date, updated_date
            )
            SELECT l.ledger_type_id, 'TEST_INCOME', '測試收入',
                1, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM accounts a
            JOIN ledgers l ON l.id = a.ledger_id
            WHERE a.id = ?
            """, accountId);

        int insertedJournalCount = jdbcTemplate.update("""
            INSERT INTO journal_entries (
                user_id, transaction_source_id,
                transaction_status_id, currency_id,
                journal_number, transaction_date,
                created_date, updated_date
            )
            SELECT l.created_by_user_id, s.id, st.id, a.currency_id,
                'TEST-COA-REFERENCE', CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM accounts a
            JOIN ledgers l ON l.id = a.ledger_id
            CROSS JOIN transaction_sources s
            CROSS JOIN transaction_statuses st
            WHERE a.id = ?
            AND st.code = 'DRAFT'
            """, accountId);

        assertThat(insertedJournalCount).isEqualTo(1);

        int insertedEntryCount = jdbcTemplate.update("""
            INSERT INTO transaction_entries (
                journal_entry_id, line_number,
                account_id, chart_of_account_id,
                transaction_type_id,
                debit_amount, credit_amount,
                created_date, updated_date
            )
            SELECT j.id, 1, a.id, ?, t.id,
                100, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM accounts a
            JOIN ledgers l ON l.id = a.ledger_id
            JOIN transaction_types t
                ON t.ledger_type_id = l.ledger_type_id
            CROSS JOIN journal_entries j
            WHERE a.id = ?
            AND j.journal_number = 'TEST-COA-REFERENCE'
            AND t.code = 'TEST_INCOME'
            """, chartOfAccountId, accountId);

        assertThat(insertedEntryCount).isEqualTo(1);
    }
}
