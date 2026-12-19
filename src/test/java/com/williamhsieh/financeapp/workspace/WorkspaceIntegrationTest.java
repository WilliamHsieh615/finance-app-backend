package com.williamhsieh.financeapp.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;

import com.jayway.jsonpath.JsonPath;

import com.williamhsieh.financeapp.support.IntegrationTestSupport;
import com.williamhsieh.financeapp.workspace.repository.WorkspaceMemberRepository;
import com.williamhsieh.financeapp.finance.account.service.OpeningEquityAccountService;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.finance.account.dto.request.PostAccountOpeningBalanceRequest;
import com.williamhsieh.financeapp.finance.account.service.AccountOpeningBalanceService;

@Transactional
class WorkspaceIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private WorkspaceMemberRepository workspaceMemberRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private OpeningEquityAccountService openingEquityAccountService;

    @Autowired
    private AccountOpeningBalanceService accountOpeningBalanceService;

    private static final String PATH = "/api/v1/workspaces";

    private static final String VALID_REQUEST = """
        {
          "workspaceTypeCode": "PERSONAL",
          "name": "我的理財",
          "note": "記錄日常收支"
        }
        """;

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
        insertChartOfAccountChangeTypeDefinitions();
        insertWorkspaceCreatePermission();
    }

    @Test
    void createsWorkspaceAndPersistsCreatorAsOwner() throws Exception {
        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + login())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.workspaceTypeCode").value("PERSONAL"))
            .andExpect(jsonPath("$.name").value("我的理財"))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.memberRoleCode").value("OWNER"))
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        Long ownerCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM workspaces w
            JOIN workspace_members m ON m.workspace_id = w.id
            JOIN workspace_member_roles r ON r.id = m.workspace_member_role_id
            JOIN users u ON u.id = m.user_id
            WHERE w.id = ?
              AND w.created_by_user_id = u.id
              AND u.email = ?
              AND r.code = 'OWNER'
              AND m.is_active = TRUE
              AND m.deleted_date IS NULL
            """, Long.class, workspaceId.longValue(), "test@example.com");

        assertThat(ownerCount).isEqualTo(1L);

        var chartOfAccountCodes = jdbcTemplate.queryForList("""
            SELECT code
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND is_active = TRUE
            AND deleted_date IS NULL
            """, String.class, workspaceId.longValue());

        assertThat(chartOfAccountCodes).containsExactlyInAnyOrder(
            "CASH_ON_HAND",
            "BANK_DEPOSITS",
            "E_WALLET_BALANCE",
            "CREDIT_CARD_PAYABLE",
            "OPENING_BALANCE_EQUITY",
            "GENERAL_INCOME",
            "GENERAL_EXPENSE"
        );

        Long initializedChangeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_change_logs cl
            JOIN chart_of_accounts coa
                ON coa.id = cl.chart_of_account_id
            JOIN chart_of_account_change_types ct
                ON ct.id = cl.chart_of_account_change_type_id
            WHERE coa.workspace_id = ?
            AND ct.code = 'INITIALIZED'
            """, Long.class, workspaceId.longValue());

        assertThat(initializedChangeLogCount).isEqualTo(7L);

        Long validInitializedChangeLogCount =
            jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM chart_of_account_change_logs cl
                JOIN chart_of_accounts coa
                    ON coa.id = cl.chart_of_account_id
                JOIN chart_of_account_change_types ct
                    ON ct.id = cl.chart_of_account_change_type_id
                JOIN workspaces w
                    ON w.id = coa.workspace_id
                WHERE coa.workspace_id = ?
                AND ct.code = 'INITIALIZED'
                AND cl.changed_by_user_id = w.created_by_user_id
                AND cl.previous_account_class_id IS NULL
                AND cl.previous_code IS NULL
                AND cl.previous_name IS NULL
                AND cl.previous_note IS NULL
                AND cl.previous_is_active IS NULL
                AND cl.previous_deleted_date IS NULL
                AND cl.new_account_class_id = coa.account_class_id
                AND cl.new_code = coa.code
                AND cl.new_name = coa.name
                AND (
                    cl.new_note = coa.note
                    OR (cl.new_note IS NULL AND coa.note IS NULL)
                )
                AND cl.new_is_active = TRUE
                AND cl.new_deleted_date IS NULL
                AND cl.changed_date IS NOT NULL
                """, Long.class, workspaceId.longValue());

        assertThat(validInitializedChangeLogCount).isEqualTo(7L);
    }

    @Test
    void initializesChartOfAccountsFromTemplateItems() throws Exception {

        int insertedTemplateItemCount = jdbcTemplate.update("""
            INSERT INTO chart_of_account_template_items (
                chart_of_account_template_id,
                account_class_id,
                code,
                name,
                note,
                is_system,
                is_active
            )
            SELECT coat.id, ac.id,
                'ADVERTISING_EXPENSE', '廣告費',
                '記錄廣告及行銷相關費用',
                FALSE, TRUE
            FROM chart_of_account_templates coat
            CROSS JOIN account_classes ac
            WHERE coat.code = 'BASIC'
            AND ac.code = 'EXPENSE'
            """);

        assertThat(insertedTemplateItemCount).isEqualTo(1);

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + login())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        entityManager.flush();

        Long chartOfAccountCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_accounts
            WHERE workspace_id = ?
            """, Long.class, workspaceId.longValue());

        assertThat(chartOfAccountCount).isEqualTo(8L);

        var chartOfAccount = jdbcTemplate.queryForMap("""
            SELECT coa.code, coa.name, coa.note,
                coa.is_system, coa.is_active,
                ac.code AS account_class_code
            FROM chart_of_accounts coa
            JOIN account_classes ac
                ON ac.id = coa.account_class_id
            WHERE coa.workspace_id = ?
            AND coa.code = 'ADVERTISING_EXPENSE'
            """, workspaceId.longValue());

        assertThat(chartOfAccount)
            .containsEntry("code", "ADVERTISING_EXPENSE")
            .containsEntry("name", "廣告費")
            .containsEntry("note", "記錄廣告及行銷相關費用")
            .containsEntry("account_class_code", "EXPENSE")
            .containsEntry("is_system", false)
            .containsEntry("is_active", true);
    }

    @Test
    void preservesWorkspaceChartOfAccountsWhenTemplateChanges() throws Exception {

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + login())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        entityManager.flush();

        // 修改平台範本科目的名稱及備註。
        int updatedTemplateItemCount = jdbcTemplate.update("""
            UPDATE chart_of_account_template_items
            SET name = ?,
                note = ?
            WHERE code = 'GENERAL_EXPENSE'
            AND chart_of_account_template_id = (
                SELECT id
                FROM chart_of_account_templates
                WHERE code = 'BASIC'
            )
            """, "日常費用", "修改後的範本科目說明");

        assertThat(updatedTemplateItemCount).isEqualTo(1);

        // 確認既有工作區的科目資料沒有跟著改變。
        var chartOfAccount = jdbcTemplate.queryForMap("""
            SELECT code, name, note
            FROM chart_of_accounts
            WHERE workspace_id = ?
            AND code = 'GENERAL_EXPENSE'
            """, workspaceId.longValue());

        assertThat(chartOfAccount)
            .containsEntry("code", "GENERAL_EXPENSE")
            .containsEntry("name", "一般費用")
            .containsEntry("note", "記錄一般性費用支出");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "INACTIVE",
        "WRONG_ACCOUNT_CLASS",
        "NOT_SYSTEM"
    })
    void rejectsWorkspaceCreationWhenRequiredChartOfAccountIsInvalid(
        String scenario
    ) throws Exception {

        int updatedCount = switch (scenario) {

            case "INACTIVE" -> jdbcTemplate.update("""
                UPDATE chart_of_account_template_items
                SET is_active = FALSE
                WHERE code = 'OPENING_BALANCE_EQUITY'
                """);

            case "WRONG_ACCOUNT_CLASS" -> jdbcTemplate.update("""
                UPDATE chart_of_account_template_items
                SET account_class_id = (
                    SELECT id FROM account_classes
                    WHERE code = 'ASSET'
                )
                WHERE code = 'OPENING_BALANCE_EQUITY'
                """);

            case "NOT_SYSTEM" -> jdbcTemplate.update("""
                UPDATE chart_of_account_template_items
                SET is_system = FALSE
                WHERE code = 'OPENING_BALANCE_EQUITY'
                """);

            default -> throw new IllegalArgumentException(
                "未知的測試情境：" + scenario
            );
        };

        assertThat(updatedCount).isEqualTo(1);

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + login())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("REQUIRED_CHART_OF_ACCOUNT_UNAVAILABLE"));
    }

    @Test
    void rejectsCreationWithoutAccessToken() throws Exception {
        mockMvc.perform(
                post(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsWorkspaceCreationWithoutWorkspaceCreatePermission()
        throws Exception {

        // 撤銷 USER 角色的工作區建立權限。
        int updatedCount = jdbcTemplate.update("""
            UPDATE role_permissions
            SET is_active = FALSE
            WHERE role_id = (
                SELECT id FROM roles
                WHERE code = 'USER'
            )
            AND permission_id = (
                SELECT id FROM permissions
                WHERE code = 'WORKSPACE_CREATE'
            )
            """);

        assertThat(updatedCount).isEqualTo(1);

        // 撤銷權限後才登入，取得不含該權限的 JWT。
        String authorization = "Bearer " + login();

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isForbidden());

        entityManager.flush();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM workspaces
            """, Long.class))
            .isZero();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM workspace_members
            """, Long.class))
            .isZero();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_accounts
            """, Long.class))
            .isZero();
    }

    @Test
    void rejectsWorkspaceCreationAfterWorkspaceCreatePermissionRevoked()
        throws Exception {

        // 先登入，取得仍包含 WORKSPACE_CREATE 的 JWT。
        String accessToken = login();

        assertThat(
            jwtDecoder.decode(accessToken)
                .getClaimAsStringList("permissions")
        ).contains("WORKSPACE_CREATE");

        // 在 JWT 尚未過期時撤銷權限。
        int updatedCount = jdbcTemplate.update("""
            UPDATE role_permissions
            SET is_active = FALSE
            WHERE role_id = (
                SELECT id FROM roles
                WHERE code = 'USER'
            )
            AND permission_id = (
                SELECT id FROM permissions
                WHERE code = 'WORKSPACE_CREATE'
            )
            """);

        assertThat(updatedCount).isEqualTo(1);

        // 使用原本的 JWT 執行建立工作區操作。
        mockMvc.perform(
                post(PATH)
                    .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + accessToken
                    )
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isForbidden());

        entityManager.flush();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM workspaces
            """, Long.class))
            .isZero();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM workspace_members
            """, Long.class))
            .isZero();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM chart_of_accounts
            """, Long.class))
            .isZero();
    }

    @Test
    void rejectsBlankWorkspaceName() throws Exception {
        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + login())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                          "workspaceTypeCode": "PERSONAL",
                          "name": " "
                        }
                        """)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void showsJoinedWorkspacesOnlyInListAndDetail() throws Exception {
        var fixture = createSharedWorkspaceFixture();
        String authorization = "Bearer " + login();
        Long joinedWorkspaceId = fixture.joinedWorkspaceId();
        Long otherWorkspaceId = fixture.otherWorkspaceId();

        mockMvc.perform(
                get(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].name").value("共享工作區"))
            .andExpect(jsonPath("$[0].workspaceTypeCode").value("GROUP"))
            .andExpect(jsonPath("$[0].memberRoleCode").value("VIEWER"));

        mockMvc.perform(
                get(PATH + "/{workspaceId}", joinedWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("共享工作區"))
            .andExpect(jsonPath("$.memberRoleCode").value("VIEWER"));

        mockMvc.perform(
                get(PATH + "/{workspaceId}", otherWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("WORKSPACE_NOT_FOUND"));
    }

    @Test
    void createsAndReadsLedgersWithinAuthorizedWorkspaces() throws Exception {
        var fixture = createSharedWorkspaceFixture();
        String authorization = "Bearer " + login();
        Long joinedWorkspaceId = fixture.joinedWorkspaceId();
        Long otherWorkspaceId = fixture.otherWorkspaceId();

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('LEDGER', '帳本管理', TRUE)
            """);

        insertLedgerPermission("LEDGER_CREATE", "建立帳本");
        grantWorkspacePermission("OWNER", "LEDGER_CREATE");

        String createdWorkspace = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number ownedWorkspaceId = JsonPath.read(createdWorkspace, "$.id");

        Long userId = jdbcTemplate.queryForObject("""
            SELECT id FROM users WHERE email = ?
            """, Long.class, "test@example.com");

        assertThat(workspaceMemberRepository.countEffectivePermissions(
            ownedWorkspaceId.longValue(), userId, "LEDGER_CREATE"
        )).isEqualTo(1L);

        assertThat(workspaceMemberRepository.countEffectivePermissions(
            joinedWorkspaceId, userId, "LEDGER_CREATE"
        )).isZero();

        assertThat(workspaceMemberRepository.countEffectivePermissions(
            otherWorkspaceId, userId, "LEDGER_CREATE"
        )).isZero();

        var ledgerReference = createLedgerReferenceFixture();
        Long ledgerTypeId = ledgerReference.ledgerTypeId();
        Long currencyId = ledgerReference.currencyId();

        String ledgerRequest = """
            {
            "ledgerTypeId": %d,
            "baseCurrencyId": %d,
            "name": "日常收支"
            }
            """.formatted(ledgerTypeId, currencyId);

        String ledgerPath = PATH + "/{workspaceId}/ledgers";

        String ledgerResponse = mockMvc.perform(
                post(ledgerPath, ownedWorkspaceId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(ledgerRequest)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("日常收支"))
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number ledgerId = JsonPath.read(ledgerResponse, "$.id");

        Long matchingRows = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM ledgers
            WHERE id = ?
            AND workspace_id = ?
            AND created_by_user_id = ?
            """, Long.class, ledgerId.longValue(), ownedWorkspaceId.longValue(), userId);

        assertThat(matchingRows).isEqualTo(1L);

        // 同一個 Token：在其他工作區不會繼承 OWNER 的權限。
        for (Long deniedWorkspaceId : new Long[] {joinedWorkspaceId, otherWorkspaceId}) {
            mockMvc.perform(
                    post(ledgerPath, deniedWorkspaceId)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ledgerRequest)
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));
        }

        Long deniedRows = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM ledgers
            WHERE workspace_id IN (?, ?)
            AND name = ?
            """, Long.class, joinedWorkspaceId, otherWorkspaceId, "日常收支");

        assertThat(deniedRows).isZero();

        insertLedgerPermission("LEDGER_READ", "檢視帳本");
        grantWorkspacePermission("VIEWER", "LEDGER_READ");

        // 測試資料直接寫入，不透過 VIEWER 呼叫建立 API。
        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, deleted_date
            )
            VALUES
                (?, ?, ?, ?, '可見帳本', TRUE, FALSE, NULL),
                (?, ?, ?, ?, '封存帳本', TRUE, TRUE, NULL),
                (?, ?, ?, ?, '已刪除帳本', TRUE, FALSE, CURRENT_TIMESTAMP)
            """,
            joinedWorkspaceId, userId, ledgerTypeId, currencyId,
            joinedWorkspaceId, userId, ledgerTypeId, currencyId,
            joinedWorkspaceId, userId, ledgerTypeId, currencyId
        );

        mockMvc.perform(
                get(ledgerPath, joinedWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].name").value("可見帳本"));

        mockMvc.perform(
                get(ledgerPath, otherWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        mockMvc.perform(get(ledgerPath, joinedWorkspaceId))
            .andExpect(status().isUnauthorized());

        String ledgerDetailPath = ledgerPath + "/{ledgerId}";

        Long visibleLedgerId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM ledgers
            WHERE workspace_id = ? AND name = ?
            """, Long.class, joinedWorkspaceId, "可見帳本");

        mockMvc.perform(
                get(ledgerDetailPath, joinedWorkspaceId, visibleLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("可見帳本"));

        for (String hiddenLedgerName : new String[] {"封存帳本", "已刪除帳本"}) {
            Long hiddenLedgerId = jdbcTemplate.queryForObject("""
                SELECT id
                FROM ledgers
                WHERE workspace_id = ? AND name = ?
                """, Long.class, joinedWorkspaceId, hiddenLedgerName);

            mockMvc.perform(
                    get(ledgerDetailPath, joinedWorkspaceId, hiddenLedgerId)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));
        }

        // ledgerId 是前面在 OWNER 工作區建立的真實帳本 ID，
        // 不是目前網址指定的 VIEWER 工作區裡的帳本。
        mockMvc.perform(
                get(ledgerDetailPath, joinedWorkspaceId, ledgerId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        mockMvc.perform(
                get(ledgerDetailPath, otherWorkspaceId, visibleLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        mockMvc.perform(get(ledgerDetailPath, joinedWorkspaceId, visibleLedgerId))
            .andExpect(status().isUnauthorized());

        // 同一位使用者建立第二個工作區，並成為 OWNER。
        String secondWorkspaceResponse = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "workspaceTypeCode": "GROUP",
                        "name": "第二個帳務工作區"
                        }
                        """)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.memberRoleCode").value("OWNER"))
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number secondWorkspaceId = JsonPath.read(secondWorkspaceResponse, "$.id");
        assertThat(secondWorkspaceId.longValue())
            .isNotEqualTo(ownedWorkspaceId.longValue());

        // 同一個 Token、同一份帳本請求，只有 workspaceId 不同。
        mockMvc.perform(
                post(ledgerPath, secondWorkspaceId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(ledgerRequest)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("日常收支"));

        // 回到原工作區重送相同請求，應被判定為同名。
        mockMvc.perform(
                post(ledgerPath, ownedWorkspaceId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(ledgerRequest)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("LEDGER_NAME_ALREADY_EXISTS"));
    }

    @Test
    void updatesLedgerOnlyWithinAuthorizedWorkspace() throws Exception {
        var fixture = createSharedWorkspaceFixture();
        Long joinedWorkspaceId = fixture.joinedWorkspaceId();
        String authorization = "Bearer " + login();
        String ledgerDetailPath = PATH + "/{workspaceId}/ledgers/{ledgerId}";

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('LEDGER', '帳本管理', TRUE)
            """);

        insertLedgerPermission("LEDGER_READ", "檢視帳本");
        grantWorkspacePermission("VIEWER", "LEDGER_READ");

        var ledgerReference = createLedgerReferenceFixture();
        Long ledgerTypeId = ledgerReference.ledgerTypeId();
        Long currencyId = ledgerReference.currencyId();

        Long userId = jdbcTemplate.queryForObject(
            "SELECT id FROM users WHERE email = ?", Long.class, "test@example.com"
        );

        String workspaceResponse = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number ownedWorkspaceId = JsonPath.read(workspaceResponse, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            VALUES
                (?, ?, ?, ?, '日常收支', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                (?, ?, ?, ?, '可見帳本', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """,
            ownedWorkspaceId.longValue(), userId, ledgerTypeId, currencyId,
            joinedWorkspaceId, userId, ledgerTypeId, currencyId
        );

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, ownedWorkspaceId.longValue(), "日常收支");

        Long visibleLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, joinedWorkspaceId, "可見帳本");

        insertLedgerPermission("LEDGER_UPDATE", "修改帳本");
        grantWorkspacePermission("OWNER", "LEDGER_UPDATE");

        mockMvc.perform(
                put(ledgerDetailPath, ownedWorkspaceId.longValue(), ledgerId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "name": "日常收支",
                        "note": "更新後的備註"
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("日常收支"))
            .andExpect(jsonPath("$.note").value("更新後的備註"));

        // 這個測試的外層交易尚未提交，先 flush，再用 JDBC 查實際寫入的值。
        entityManager.flush();

        String savedNote = jdbcTemplate.queryForObject("""
            SELECT note FROM ledgers WHERE id = ? AND workspace_id = ?
            """, String.class, ledgerId.longValue(), ownedWorkspaceId.longValue());

        assertThat(savedNote).isEqualTo("更新後的備註");
        
        mockMvc.perform(
                put(ledgerDetailPath, joinedWorkspaceId, visibleLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "name": "不應被修改的名稱",
                        "note": "不應被寫入的備註"
                        }
                        """)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        mockMvc.perform(
                get(ledgerDetailPath, joinedWorkspaceId, visibleLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("可見帳本"))
            .andExpect(jsonPath("$.note").doesNotExist());

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            VALUES (?, ?, ?, ?, '家庭預算', TRUE, FALSE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, ownedWorkspaceId.longValue(), userId, ledgerTypeId, currencyId);

        mockMvc.perform(
                put(ledgerDetailPath, ownedWorkspaceId.longValue(), ledgerId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "name": "家庭預算",
                        "note": "這筆備註不應被寫入"
                        }
                        """)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("LEDGER_NAME_ALREADY_EXISTS"));

        var unchangedLedger = jdbcTemplate.queryForMap("""
            SELECT name, note
            FROM ledgers
            WHERE id = ? AND workspace_id = ?
            """, ledgerId.longValue(), ownedWorkspaceId.longValue());

        assertThat(unchangedLedger)
            .containsEntry("name", "日常收支")
            .containsEntry("note", "更新後的備註");

        mockMvc.perform(
                put(ledgerDetailPath, ownedWorkspaceId.longValue(), visibleLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "name": "不應跨工作區改名",
                        "note": "不應跨工作區寫入"
                        }
                        """)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        // 用帳本真正所屬的工作區查詢，確認內容沒有變更。
        mockMvc.perform(
                get(ledgerDetailPath, joinedWorkspaceId, visibleLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("可見帳本"))
            .andExpect(jsonPath("$.note").doesNotExist());
    }

    @Test
    void archivesAndUnarchivesLedgersWithinAuthorizedWorkspace() throws Exception {
        var fixture = createSharedWorkspaceFixture();
        Long joinedWorkspaceId = fixture.joinedWorkspaceId();
        String authorization = "Bearer " + login();

        Long otherWorkspaceId = fixture.otherWorkspaceId();
        String ledgerPath = PATH + "/{workspaceId}/ledgers";
        String ledgerDetailPath = ledgerPath + "/{ledgerId}";

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('LEDGER', '帳本管理', TRUE)
            """);

        insertLedgerPermission("LEDGER_READ", "檢視帳本");
        grantWorkspacePermission("VIEWER", "LEDGER_READ");

        var ledgerReference = createLedgerReferenceFixture();
        Long ledgerTypeId = ledgerReference.ledgerTypeId();
        Long currencyId = ledgerReference.currencyId();

        Long userId = jdbcTemplate.queryForObject(
            "SELECT id FROM users WHERE email = ?", Long.class, "test@example.com"
        );

        String workspaceResponse = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number ownedWorkspaceId = JsonPath.read(workspaceResponse, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            VALUES
                (?, ?, ?, ?, '日常收支', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                (?, ?, ?, ?, '可見帳本', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """,
            ownedWorkspaceId.longValue(), userId, ledgerTypeId, currencyId,
            joinedWorkspaceId, userId, ledgerTypeId, currencyId
        );

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, ownedWorkspaceId.longValue(), "日常收支");

        Long visibleLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, joinedWorkspaceId, "可見帳本");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            VALUES (?, ?, ?, ?, '封存帳本', TRUE, TRUE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, joinedWorkspaceId, userId, ledgerTypeId, currencyId);

        insertLedgerPermission("LEDGER_ARCHIVE", "封存帳本");
        grantWorkspacePermission("OWNER", "LEDGER_ARCHIVE");

        String archivePath = ledgerDetailPath + "/archive";

        mockMvc.perform(
                post(archivePath, ownedWorkspaceId.longValue(), ledgerId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();

        String archiveStateSql = """
            SELECT is_archived, archived_date
            FROM ledgers
            WHERE id = ? AND workspace_id = ?
            """;

        var archivedLedger = jdbcTemplate.queryForMap(
            archiveStateSql, ledgerId.longValue(), ownedWorkspaceId.longValue()
        );

        assertThat(archivedLedger).containsEntry("is_archived", true);
        assertThat(archivedLedger.get("archived_date")).isNotNull();

        // 模擬較早就已封存的帳本，避免兩次請求落在同一秒而誤判通過。
        jdbcTemplate.update("""
            UPDATE ledgers
            SET archived_date = TIMESTAMP '2020-01-01 12:00:00'
            WHERE id = ? AND workspace_id = ?
            """, ledgerId.longValue(), ownedWorkspaceId.longValue());

        entityManager.clear();

        Object previousArchivedDate = jdbcTemplate.queryForMap(
            archiveStateSql, ledgerId.longValue(), ownedWorkspaceId.longValue()
        ).get("archived_date");

        mockMvc.perform(
                post(archivePath, ownedWorkspaceId.longValue(), ledgerId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();

        var archivedLedgerAfterRetry = jdbcTemplate.queryForMap(
            archiveStateSql, ledgerId.longValue(), ownedWorkspaceId.longValue()
        );

        assertThat(archivedLedgerAfterRetry)
            .containsEntry("is_archived", true)
            .containsEntry("archived_date", previousArchivedDate);
    
        // 帳本屬於網址指定的工作區，但登入者在這裡只有 VIEWER 角色。
        mockMvc.perform(
                post(archivePath, joinedWorkspaceId, visibleLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        // 登入者在網址指定的工作區有封存權限，但帳本不屬於該工作區。
        mockMvc.perform(
                post(archivePath, ownedWorkspaceId.longValue(), visibleLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        entityManager.flush();

        var untouchedLedger = jdbcTemplate.queryForMap(
            archiveStateSql, visibleLedgerId, joinedWorkspaceId
        );

        assertThat(untouchedLedger)
            .containsEntry("is_archived", false)
            .containsEntry("archived_date", null);
    
        // 沿用前面已建立的 LEDGER_READ，讓 OWNER 能驗證帳本解除封存前後的可見性。
        grantWorkspacePermission("OWNER", "LEDGER_READ");

        long ownerWorkspaceId = ownedWorkspaceId.longValue();
        long archivedLedgerId = ledgerId.longValue();

        mockMvc.perform(
                get(ledgerDetailPath, ownerWorkspaceId, archivedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        String unarchivePath = ledgerDetailPath + "/unarchive";

        // 第一次解除封存和重送都應成功。
        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(
                    post(unarchivePath, ownerWorkspaceId, archivedLedgerId)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                )
                .andExpect(status().isNoContent());

            entityManager.flush();

            assertThat(jdbcTemplate.queryForMap(
                archiveStateSql, archivedLedgerId, ownerWorkspaceId
            ))
                .containsEntry("is_archived", false)
                .containsEntry("archived_date", null);
        }

        mockMvc.perform(
                get(ledgerDetailPath, ownerWorkspaceId, archivedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("日常收支"))
            .andExpect(jsonPath("$.archived").value(false));

        mockMvc.perform(
                get(ledgerPath, ownerWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[*].name").value(
                org.hamcrest.Matchers.hasItem("日常收支")
            ));

        Long viewerArchivedLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, joinedWorkspaceId, "封存帳本");

        // 帳本屬於這個工作區，但登入者在這裡只有 VIEWER 角色。
        mockMvc.perform(
                post(unarchivePath, joinedWorkspaceId, viewerArchivedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        // 登入者在網址指定的工作區有權限，但帳本屬於另一個工作區。
        mockMvc.perform(
                post(unarchivePath, ownerWorkspaceId, viewerArchivedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        // 用同一工作區內、同時已封存及已軟刪除的帳本，單獨驗證軟刪除限制。
        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, deleted_date,
                created_date, updated_date
            )
            VALUES (?, ?, ?, ?, '已刪除的封存帳本', TRUE, TRUE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, ownerWorkspaceId, userId, ledgerTypeId, currencyId);

        Long deletedArchivedLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, ownerWorkspaceId, "已刪除的封存帳本");

        mockMvc.perform(
                post(unarchivePath, ownerWorkspaceId, deletedArchivedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        entityManager.flush();

        assertThat(jdbcTemplate.queryForMap(
            archiveStateSql, viewerArchivedLedgerId, joinedWorkspaceId
        )).containsEntry("is_archived", true);

        assertThat(jdbcTemplate.queryForMap(
            archiveStateSql, deletedArchivedLedgerId, ownerWorkspaceId
        )).containsEntry("is_archived", true);

        // 在 OWNER 工作區重新封存「日常收支」，驗證它不會混入 VIEWER 工作區的清單。
        mockMvc.perform(
                post(archivePath, ownerWorkspaceId, archivedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();

        // 在 VIEWER 工作區建立一筆已封存且已軟刪除的帳本。
        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, deleted_date,
                created_date, updated_date
            )
            VALUES (?, ?, ?, ?, '不應列出的封存帳本', TRUE, TRUE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, joinedWorkspaceId, userId, ledgerTypeId, currencyId);

        String archivedLedgerPath = ledgerPath + "/archived";

        mockMvc.perform(
                get(archivedLedgerPath, joinedWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].name").value("封存帳本"))
            .andExpect(jsonPath("$[0].archived").value(true));

        mockMvc.perform(
                get(archivedLedgerPath, otherWorkspaceId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        mockMvc.perform(get(archivedLedgerPath, joinedWorkspaceId))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void softDeletesArchivedLedgerWithoutAccounts() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('LEDGER', '帳本管理', TRUE)
            """);

        insertLedgerPermission("LEDGER_READ", "檢視帳本");
        insertLedgerPermission("LEDGER_ARCHIVE", "封存帳本");
        insertLedgerPermission("LEDGER_DELETE", "軟刪除帳本");
        grantWorkspacePermission("OWNER", "LEDGER_READ");
        grantWorkspacePermission("OWNER", "LEDGER_ARCHIVE");
        grantWorkspacePermission("OWNER", "LEDGER_DELETE");

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        String ledgerPath = PATH + "/{workspaceId}/ledgers";
        String ledgerDetailPath = ledgerPath + "/{ledgerId}";

        mockMvc.perform(
                get(ledgerPath + "/archived", workspaceId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].name").value("待刪除帳本"));

        mockMvc.perform(delete(ledgerDetailPath, workspaceId.longValue(), ledgerId))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(
                delete(ledgerDetailPath, workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();

        var deletedLedger = jdbcTemplate.queryForMap("""
            SELECT is_active, is_archived, deleted_date
            FROM ledgers
            WHERE id = ? AND workspace_id = ?
            """, ledgerId, workspaceId.longValue());

        assertThat(deletedLedger)
            .containsEntry("is_active", false)
            .containsEntry("is_archived", true);
        assertThat(deletedLedger.get("deleted_date")).isNotNull();

        mockMvc.perform(
                get(ledgerPath + "/archived", workspaceId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(
                post(ledgerDetailPath + "/unarchive", workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        mockMvc.perform(
                delete(ledgerDetailPath, workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        entityManager.flush();

        var ledgerAfterRetry = jdbcTemplate.queryForMap("""
            SELECT deleted_date
            FROM ledgers
            WHERE id = ? AND workspace_id = ?
            """, ledgerId, workspaceId.longValue());

        assertThat(ledgerAfterRetry)
            .containsEntry("deleted_date", deletedLedger.get("deleted_date"));
    }

    @Test
    void rejectsDeletingUnarchivedLedger() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('LEDGER', '帳本管理', TRUE)
            """);

        insertLedgerPermission("LEDGER_DELETE", "軟刪除帳本");
        grantWorkspacePermission("OWNER", "LEDGER_DELETE");

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        mockMvc.perform(
                delete(PATH + "/{workspaceId}/ledgers/{ledgerId}",
                    workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_ARCHIVED"));

        entityManager.flush();

        var unchangedLedger = jdbcTemplate.queryForMap("""
            SELECT is_active, is_archived, deleted_date
            FROM ledgers
            WHERE id = ? AND workspace_id = ?
            """, ledgerId, workspaceId.longValue());

        assertThat(unchangedLedger)
            .containsEntry("is_active", true)
            .containsEntry("is_archived", false)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsDeletingArchivedLedgerWithAccountHistory() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('LEDGER', '帳本管理', TRUE)
            """);

        insertLedgerPermission("LEDGER_DELETE", "軟刪除帳本");
        grantWorkspacePermission("OWNER", "LEDGER_DELETE");

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'CASH', '現金', FALSE,
                TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes
            WHERE code = 'ASSET'
            """, ledgerReference.ledgerTypeId());

        long cashChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        int insertedAccounts = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active,
                created_date, updated_date, deleted_date
            )
            SELECT ?, id, ?, ?, '已刪除的現金帳戶', 0, FALSE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_types
            WHERE ledger_type_id = ? AND code = 'CASH'
            """, ledgerId, cashChartOfAccountId, ledgerReference.currencyId(),
            ledgerReference.ledgerTypeId());

        assertThat(insertedAccounts).isEqualTo(1);

        mockMvc.perform(
                delete(PATH + "/{workspaceId}/ledgers/{ledgerId}",
                    workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("LEDGER_HAS_ACCOUNTS"));

        entityManager.flush();

        var unchangedLedger = jdbcTemplate.queryForMap("""
            SELECT is_active, is_archived, deleted_date
            FROM ledgers
            WHERE id = ? AND workspace_id = ?
            """, ledgerId, workspaceId.longValue());

        assertThat(unchangedLedger)
            .containsEntry("is_active", true)
            .containsEntry("is_archived", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsDeletingLedgerWithoutPermissionOrAcrossWorkspaces() throws Exception {
        var fixture = createSharedWorkspaceFixture();
        Long joinedWorkspaceId = fixture.joinedWorkspaceId();
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('LEDGER', '帳本管理', TRUE)
            """);

        insertLedgerPermission("LEDGER_DELETE", "軟刪除帳本");
        grantWorkspacePermission("OWNER", "LEDGER_DELETE");

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, joinedWorkspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, joinedWorkspaceId.longValue(), "待刪除帳本");

        String ledgerDetailPath = PATH + "/{workspaceId}/ledgers/{ledgerId}";

        mockMvc.perform(
                delete(ledgerDetailPath, joinedWorkspaceId, ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        mockMvc.perform(
                delete(ledgerDetailPath, workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        entityManager.flush();

        var unchangedLedger = jdbcTemplate.queryForMap("""
            SELECT is_active, is_archived, deleted_date
            FROM ledgers
            WHERE id = ? AND workspace_id = ?
            """, ledgerId, joinedWorkspaceId);

        assertThat(unchangedLedger)
            .containsEntry("is_active", true)
            .containsEntry("is_archived", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsWorkspaceListWithoutAccessToken() throws Exception {
        mockMvc.perform(get(PATH))
            .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void excludesInactiveOrSoftDeletedMembership(boolean softDeleted)
        throws Exception {

        String authorization = "Bearer " + login();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        mockMvc.perform(
            get(PATH + "/{workspaceId}", workspaceId.longValue())
                .header(HttpHeaders.AUTHORIZATION, authorization)
        )
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.memberRoleCode").value("OWNER"));

        // 先確認尚未變更成員資格時，工作區確實可見。
        mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(workspaceId.intValue()));

        int updated = jdbcTemplate.update("""
            UPDATE workspace_members
            SET is_active = ?,
                deleted_date = CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE NULL END
            WHERE workspace_id = ?
            AND user_id = (SELECT id FROM users WHERE email = ?)
            """, softDeleted, softDeleted, workspaceId.longValue(), "test@example.com");

        assertThat(updated).isEqualTo(1);

        mockMvc.perform(
            get(PATH + "/{workspaceId}", workspaceId.longValue())
                .header(HttpHeaders.AUTHORIZATION, authorization)
        )
        .andExpect(status().isNotFound())
        .andExpect(jsonPath("$.code").value("WORKSPACE_NOT_FOUND"));

        mockMvc.perform(get(PATH).header(HttpHeaders.AUTHORIZATION, authorization))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void returnsOnlyAvailableAccountTypesForLedger() throws Exception {
        var fixture = createSharedWorkspaceFixture();
        Long joinedWorkspaceId = fixture.joinedWorkspaceId();
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('LEDGER', '帳本管理', TRUE)
            """);

        insertLedgerPermission("LEDGER_READ", "檢視帳本");
        grantWorkspacePermission("OWNER", "LEDGER_READ");

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        jdbcTemplate.update("""
            INSERT INTO ledger_types (code, name, is_active, created_date, updated_date)
            VALUES ('INVESTMENT', '投資帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        int insertedAccountTypes = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date, deleted_date
            )
            SELECT lt.id, ac.id, fixture.code, fixture.name, FALSE,
                fixture.active, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                CASE WHEN fixture.soft_deleted THEN CURRENT_TIMESTAMP ELSE NULL END
            FROM (
                SELECT 'CASHFLOW' AS ledger_code, 'CASH' AS code, '現金' AS name,
                    TRUE AS active, FALSE AS soft_deleted
                UNION ALL SELECT 'CASHFLOW', 'BANK', '銀行存款', TRUE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'INACTIVE', '停用類型', FALSE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'DELETED', '軟刪除類型', TRUE, TRUE
                UNION ALL SELECT 'INVESTMENT', 'STOCK', '股票', TRUE, FALSE
            ) fixture
            JOIN ledger_types lt ON lt.code = fixture.ledger_code
            JOIN account_classes ac ON ac.code = 'ASSET'
            """);

        assertThat(insertedAccountTypes).isEqualTo(5);

        int insertedOpeningEquityType = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'OPENING_BALANCE_EQUITY', '期初餘額權益', FALSE,
                TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes
            WHERE code = 'EQUITY'
            """, ledgerReference.ledgerTypeId());

        assertThat(insertedOpeningEquityType).isEqualTo(1);

        mockMvc.perform(
                get(PATH + "/{workspaceId}/ledgers/{ledgerId}/account-types",
                    workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].id").isNumber())
            .andExpect(jsonPath("$[0].code").value("BANK"))
            .andExpect(jsonPath("$[0].name").value("銀行存款"))
            .andExpect(jsonPath("$[1].code").value("CASH"));

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '共享收支帳本', TRUE, FALSE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, joinedWorkspaceId, ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "other@example.com");

        Long sharedLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, joinedWorkspaceId, "共享收支帳本");

        String accountTypePath =
            PATH + "/{workspaceId}/ledgers/{ledgerId}/account-types";

        // 在共享工作區是 VIEWER，但這個測試沒有授予 VIEWER 的 LEDGER_READ。
        mockMvc.perform(
                get(accountTypePath, joinedWorkspaceId, sharedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        // 自己的工作區有讀取權限，但不能用它查共享工作區的帳本。
        mockMvc.perform(
                get(accountTypePath, workspaceId.longValue(), sharedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        mockMvc.perform(get(accountTypePath, workspaceId.longValue(), ledgerId))
            .andExpect(status().isUnauthorized());

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        int insertedCreatePermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_CREATE', '建立帳戶', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedCreatePermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_CREATE");

        Long openingEquityTypeId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_types
            WHERE ledger_type_id = ? AND code = 'OPENING_BALANCE_EQUITY'
            """, Long.class, ledgerReference.ledgerTypeId());

        String openingEquityRequest = """
            {
            "accountTypeId": %d,
            "currencyId": %d,
            "name": "手動建立的期初權益"
            }
            """.formatted(openingEquityTypeId, ledgerReference.currencyId());

        mockMvc.perform(
                post(PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts",
                    workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(openingEquityRequest)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_TYPE_NOT_FOUND"));

        entityManager.flush();

        Long manuallyCreatedAccounts = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM accounts
            WHERE ledger_id = ? AND account_type_id = ?
            """, Long.class, ledgerId, openingEquityTypeId);

        assertThat(manuallyCreatedAccounts).isZero();
    }

    @Test
    void createsAccountInRequestedLedgerWithZeroBalances() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        jdbcTemplate.update("""
            INSERT INTO ledger_types (code, name, is_active, created_date, updated_date)
            VALUES ('INVESTMENT', '投資帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        int insertedAccountTypes = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date, deleted_date
            )
            SELECT lt.id, ac.id, fixture.code, fixture.name, FALSE,
                fixture.active, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                CASE WHEN fixture.soft_deleted THEN CURRENT_TIMESTAMP ELSE NULL END
            FROM (
                SELECT 'CASHFLOW' AS ledger_code, 'CASH' AS code, '現金' AS name,
                    TRUE AS active, FALSE AS soft_deleted
                UNION ALL SELECT 'CASHFLOW', 'BANK', '銀行存款', TRUE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'INACTIVE', '停用類型', FALSE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'DELETED', '軟刪除類型', TRUE, TRUE
                UNION ALL SELECT 'INVESTMENT', 'STOCK', '股票', TRUE, FALSE
            ) fixture
            JOIN ledger_types lt ON lt.code = fixture.ledger_code
            JOIN account_classes ac ON ac.code = 'ASSET'
            """);

        assertThat(insertedAccountTypes).isEqualTo(5);

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        int insertedPermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_CREATE', '建立帳戶', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedPermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_CREATE");

        Long accountTypeId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_types WHERE ledger_type_id = ? AND code = 'CASH'
            """, Long.class, ledgerReference.ledgerTypeId());

        Long currencyId = ledgerReference.currencyId();

        String accountRequest = """
            {
            "accountTypeId": %d,
            "currencyId": %d,
            "name": "日常現金"
            }
            """.formatted(accountTypeId, currencyId);

        var sharedFixture = createSharedWorkspaceFixture();
        Long joinedWorkspaceId = sharedFixture.joinedWorkspaceId();

        long sharedCashChartOfAccountId = insertChartOfAccount(
            joinedWorkspaceId, "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        int deactivatedChartOfAccountCount = jdbcTemplate.update("""
            UPDATE chart_of_accounts
            SET is_active = FALSE
            WHERE workspace_id = ?
            AND code = 'CASH_ON_HAND'
            """, workspaceId.longValue());

        assertThat(deactivatedChartOfAccountCount).isEqualTo(1);

        entityManager.flush();
        entityManager.clear();

        // 此時只有共享工作區有科目，請求仍然是對自己的工作區送出。
        mockMvc.perform(
                post(PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts",
                    workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(accountRequest)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("CHART_OF_ACCOUNT_UNAVAILABLE"));

        entityManager.flush();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM accounts
            WHERE ledger_id = ?
            """, Long.class, ledgerId))
            .isZero();

        int reactivatedChartOfAccountCount = jdbcTemplate.update("""
            UPDATE chart_of_accounts
            SET is_active = TRUE
            WHERE workspace_id = ?
            AND code = 'CASH_ON_HAND'
            """, workspaceId.longValue());

        assertThat(reactivatedChartOfAccountCount).isEqualTo(1);

        entityManager.flush();
        entityManager.clear();

        long cashChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        String accountResponse = mockMvc.perform(
                post(PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts",
                    workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(accountRequest)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("日常現金"))
            .andExpect(jsonPath("$.accountType.code").value("CASH"))
            .andExpect(jsonPath("$.currency.code").value("TWD"))
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number accountId = JsonPath.read(accountResponse, "$.id");
        entityManager.flush();

        Long matchingAccounts = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM accounts
            WHERE id = ?
            AND ledger_id = ?
            AND account_type_id = ?
            AND chart_of_account_id = ?
            AND currency_id = ?
            AND current_balance = 0
            AND is_active = TRUE
            """, Long.class, accountId.longValue(), ledgerId, accountTypeId,
            cashChartOfAccountId, currencyId);

        assertThat(matchingAccounts).isEqualTo(1L);

        Long stockAccountTypeId = jdbcTemplate.queryForObject("""
            SELECT at.id
            FROM account_types at
            JOIN ledger_types lt ON lt.id = at.ledger_type_id
            WHERE lt.code = 'INVESTMENT' AND at.code = 'STOCK'
            """, Long.class);

        String invalidAccountRequest = """
            {
            "accountTypeId": %d,
            "currencyId": %d,
            "name": "不應建立的股票帳戶"
            }
            """.formatted(stockAccountTypeId, currencyId);

        mockMvc.perform(
                post(PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts",
                    workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(invalidAccountRequest)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_TYPE_NOT_FOUND"));

        entityManager.flush();

        Long rejectedAccounts = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM accounts
            WHERE ledger_id = ? AND name = ?
            """, Long.class, ledgerId, "不應建立的股票帳戶");

        assertThat(rejectedAccounts).isZero();

        String duplicateAccountRequest = """
            {
                "accountTypeId": %d,
                "currencyId": %d,
                "name": "  日常現金  "
            }
            """.formatted(accountTypeId, currencyId);

        mockMvc.perform(
                post(PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts",
                    workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(duplicateAccountRequest)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NAME_ALREADY_EXISTS"));

        entityManager.flush();

        Long accountCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM accounts WHERE ledger_id = ?
            """, Long.class, ledgerId);

        assertThat(accountCount).isEqualTo(1L);

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '共享測試帳本', TRUE, FALSE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, joinedWorkspaceId, ledgerReference.ledgerTypeId(),
            currencyId, "other@example.com");

        Long sharedLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, joinedWorkspaceId, "共享測試帳本");

        String accountPath = PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts";

        // 帳本屬於網址指定的工作區，但登入者在這裡只有 VIEWER 角色。
        mockMvc.perform(
                post(accountPath, joinedWorkspaceId, sharedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(accountRequest)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        // 登入者在自己的工作區有 ACCOUNT_CREATE，但這本帳不屬於該工作區。
        mockMvc.perform(
                post(accountPath, workspaceId.longValue(), sharedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(accountRequest)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        entityManager.flush();

        Long sharedAccountCount = jdbcTemplate.queryForObject(
            "SELECT COUNT(*) FROM accounts WHERE ledger_id = ?",
            Long.class,
            sharedLedgerId
        );

        assertThat(sharedAccountCount).isZero();

        int insertedReadPermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_READ', '查看帳戶', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedReadPermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_READ");

        int insertedAccounts = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active,
                created_date, updated_date, deleted_date
            )
            VALUES
                (?, ?, ?, ?, '停用帳戶', 0, FALSE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, NULL),
                (?, ?, ?, ?, '軟刪除帳戶', 0, TRUE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                (?, ?, ?, ?, '其他帳本的帳戶', 0, TRUE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, NULL)
            """,
            ledgerId, accountTypeId, cashChartOfAccountId, currencyId,
            ledgerId, accountTypeId, cashChartOfAccountId, currencyId,
            sharedLedgerId, accountTypeId, sharedCashChartOfAccountId, currencyId
        );

        assertThat(insertedAccounts).isEqualTo(3);

        mockMvc.perform(
                get(accountPath, workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[*].name").value(
                org.hamcrest.Matchers.containsInAnyOrder("日常現金", "停用帳戶")
            ))
            .andExpect(jsonPath("$[?(@.name == '停用帳戶')].active").value(
                org.hamcrest.Matchers.contains(false)
            ));

        // 帳本屬於共享工作區，但測試中的 VIEWER 沒有 ACCOUNT_READ。
        mockMvc.perform(
                get(accountPath, joinedWorkspaceId, sharedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        // 自己的工作區有 ACCOUNT_READ，但共享帳本不屬於這個工作區。
        mockMvc.perform(
                get(accountPath, workspaceId.longValue(), sharedLedgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        mockMvc.perform(get(accountPath, workspaceId.longValue(), ledgerId))
            .andExpect(status().isUnauthorized());

        // 在同一工作區建立第二本可讀的帳本，不需要額外授予 LEDGER_CREATE。
        int insertedLedgers = jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            SELECT workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                '詳情測試的第二本帳', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM ledgers
            WHERE id = ? AND workspace_id = ?
            """, ledgerId, workspaceId.longValue());

        assertThat(insertedLedgers).isEqualTo(1);

        Long secondLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "詳情測試的第二本帳");

        String accountDetailPath = accountPath + "/{accountId}";

        mockMvc.perform(
                get(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("日常現金"))
            .andExpect(jsonPath("$.ledgerId").value(
                org.hamcrest.Matchers.is(ledgerId), Long.class
            ));

        mockMvc.perform(
                get(accountDetailPath, workspaceId.longValue(), secondLedgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        Long inactiveAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = ?
            """, Long.class, ledgerId, "停用帳戶");

        Long deletedAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = ?
            """, Long.class, ledgerId, "軟刪除帳戶");

        mockMvc.perform(
                get(accountDetailPath, workspaceId.longValue(), ledgerId, inactiveAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("停用帳戶"))
            .andExpect(jsonPath("$.active").value(false));

        mockMvc.perform(
                get(accountDetailPath, workspaceId.longValue(), ledgerId, deletedAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        int insertedUpdatePermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_UPDATE', '修改帳戶基本資料', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedUpdatePermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_UPDATE");

        mockMvc.perform(
                put(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "name": "日常現金",
                        "note": "更新後的現金帳戶備註"
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("日常現金"))
            .andExpect(jsonPath("$.note").value("更新後的現金帳戶備註"));

        entityManager.flush();

        var updatedAccount = jdbcTemplate.queryForMap("""
            SELECT name, note
            FROM accounts
            WHERE id = ? AND ledger_id = ?
            """, accountId.longValue(), ledgerId);

        assertThat(updatedAccount)
            .containsEntry("name", "日常現金")
            .containsEntry("note", "更新後的現金帳戶備註");

        mockMvc.perform(
                put(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "name": "停用帳戶",
                        "note": "這筆備註不應被寫入"
                        }
                        """)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NAME_ALREADY_EXISTS"));

        entityManager.flush();

        var unchangedAccount = jdbcTemplate.queryForMap("""
            SELECT name, note
            FROM accounts
            WHERE id = ? AND ledger_id = ?
            """, accountId.longValue(), ledgerId);

        assertThat(unchangedAccount)
            .containsEntry("name", "日常現金")
            .containsEntry("note", "更新後的現金帳戶備註");

        Long sharedAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = ?
            """, Long.class, sharedLedgerId, "其他帳本的帳戶");

        String deniedUpdateRequest = """
            {
            "name": "不應被改名",
            "note": "不應被寫入"
            }
            """;

        // 帳戶與網址中的工作區、帳本都相符，但 VIEWER 沒有修改權限。
        mockMvc.perform(
                put(accountDetailPath, joinedWorkspaceId, sharedLedgerId, sharedAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(deniedUpdateRequest)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        // 同一工作區內兩本帳都存在，但「日常現金」不屬於第二本帳。
        mockMvc.perform(
                put(accountDetailPath, workspaceId.longValue(), secondLedgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(deniedUpdateRequest)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        entityManager.flush();

        String accountStateSql = """
            SELECT name, note FROM accounts WHERE id = ? AND ledger_id = ?
            """;

        assertThat(jdbcTemplate.queryForMap(accountStateSql, sharedAccountId, sharedLedgerId))
            .containsEntry("name", "其他帳本的帳戶")
            .containsEntry("note", null);

        assertThat(jdbcTemplate.queryForMap(accountStateSql, accountId.longValue(), ledgerId))
            .containsEntry("name", "日常現金")
            .containsEntry("note", "更新後的現金帳戶備註");

        mockMvc.perform(
                put(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "name": "   ",
                        "note": "驗證失敗時不應寫入"
                        }
                        """)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.fieldErrors[*].field").value(
                org.hamcrest.Matchers.hasItem("name")
            ));

        entityManager.flush();

        assertThat(jdbcTemplate.queryForMap(accountStateSql, accountId.longValue(), ledgerId))
            .containsEntry("name", "日常現金")
            .containsEntry("note", "更新後的現金帳戶備註");

        mockMvc.perform(
                put(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "name": "日常現金",
                        "legalName": "家用現金",
                        "note": "待清除的備註"
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.legalName").value("家用現金"))
            .andExpect(jsonPath("$.note").value("待清除的備註"));

        mockMvc.perform(
                put(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "name": "日常現金"
                        }
                        """)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("日常現金"));

        entityManager.flush();

        var clearedAccount = jdbcTemplate.queryForMap("""
            SELECT name, legal_name, note
            FROM accounts
            WHERE id = ? AND ledger_id = ?
            """, accountId.longValue(), ledgerId);

        assertThat(clearedAccount)
            .containsEntry("name", "日常現金")
            .containsEntry("legal_name", null)
            .containsEntry("note", null);
    }

    @Test
    void changesAccountStatusOnlyWithinAuthorizedLedger() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        jdbcTemplate.update("""
            INSERT INTO ledger_types (code, name, is_active, created_date, updated_date)
            VALUES ('INVESTMENT', '投資帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        int insertedAccountTypes = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date, deleted_date
            )
            SELECT lt.id, ac.id, fixture.code, fixture.name, FALSE,
                fixture.active, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                CASE WHEN fixture.soft_deleted THEN CURRENT_TIMESTAMP ELSE NULL END
            FROM (
                SELECT 'CASHFLOW' AS ledger_code, 'CASH' AS code, '現金' AS name,
                    TRUE AS active, FALSE AS soft_deleted
                UNION ALL SELECT 'CASHFLOW', 'BANK', '銀行存款', TRUE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'INACTIVE', '停用類型', FALSE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'DELETED', '軟刪除類型', TRUE, TRUE
                UNION ALL SELECT 'INVESTMENT', 'STOCK', '股票', TRUE, FALSE
            ) fixture
            JOIN ledger_types lt ON lt.code = fixture.ledger_code
            JOIN account_classes ac ON ac.code = 'ASSET'
            """);

        assertThat(insertedAccountTypes).isEqualTo(5);

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        int insertedPermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_CREATE', '建立帳戶', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedPermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_CREATE");

        Long accountTypeId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_types WHERE ledger_type_id = ? AND code = 'CASH'
            """, Long.class, ledgerReference.ledgerTypeId());

        Long currencyId = ledgerReference.currencyId();

        long cashChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        String accountRequest = """
            {
            "accountTypeId": %d,
            "currencyId": %d,
            "name": "日常現金"
            }
            """.formatted(accountTypeId, currencyId);

        String accountResponse = mockMvc.perform(
                post(PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts",
                    workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(accountRequest)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("日常現金"))
            .andExpect(jsonPath("$.accountType.code").value("CASH"))
            .andExpect(jsonPath("$.currency.code").value("TWD"))
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number accountId = JsonPath.read(accountResponse, "$.id");
        entityManager.flush();

        var sharedFixture = createSharedWorkspaceFixture();
        Long joinedWorkspaceId = sharedFixture.joinedWorkspaceId();

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '共享測試帳本', TRUE, FALSE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, joinedWorkspaceId, ledgerReference.ledgerTypeId(),
            currencyId, "other@example.com");

        Long sharedLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, joinedWorkspaceId, "共享測試帳本");

        String accountPath = PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts";

        long sharedCashChartOfAccountId = insertChartOfAccount(
            joinedWorkspaceId, "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        int insertedAccounts = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active,
                created_date, updated_date, deleted_date
            )
            VALUES
                (?, ?, ?, ?, '停用帳戶', 0, FALSE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, NULL),
                (?, ?, ?, ?, '軟刪除帳戶', 0, TRUE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                (?, ?, ?, ?, '其他帳本的帳戶', 0, TRUE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, NULL)
            """,
            ledgerId, accountTypeId, cashChartOfAccountId, currencyId,
            ledgerId, accountTypeId, cashChartOfAccountId, currencyId,
            sharedLedgerId, accountTypeId, sharedCashChartOfAccountId, currencyId
        );

        assertThat(insertedAccounts).isEqualTo(3);

        // 在同一工作區建立第二本可讀的帳本，不需要額外授予 LEDGER_CREATE。
        int insertedLedgers = jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            SELECT workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                '詳情測試的第二本帳', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM ledgers
            WHERE id = ? AND workspace_id = ?
            """, ledgerId, workspaceId.longValue());

        assertThat(insertedLedgers).isEqualTo(1);

        Long secondLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "詳情測試的第二本帳");

        String accountDetailPath = accountPath + "/{accountId}";

        Long deletedAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = ?
            """, Long.class, ledgerId, "軟刪除帳戶");

        Long sharedAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = ?
            """, Long.class, sharedLedgerId, "其他帳本的帳戶");

        int insertedStatusPermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_STATUS_UPDATE', '變更帳戶啟用狀態', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedStatusPermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_STATUS_UPDATE");

        String accountStatusSql = """
            SELECT is_active, current_balance, deleted_date
            FROM accounts
            WHERE id = ? AND ledger_id = ?
            """;

        var beforeStatusChange = jdbcTemplate.queryForMap(
            accountStatusSql, accountId.longValue(), ledgerId
        );

        assertThat(beforeStatusChange).containsEntry("is_active", true);

        for (String action : new String[] {"deactivate", "activate"}) {
            mockMvc.perform(
                    post(accountDetailPath + "/" + action,
                        workspaceId.longValue(), ledgerId, accountId.longValue())
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                )
                .andExpect(status().isNoContent());

            entityManager.flush();

            assertThat(jdbcTemplate.queryForMap(
                accountStatusSql, accountId.longValue(), ledgerId
            ))
                .containsEntry("is_active", "activate".equals(action))
                .containsEntry("current_balance", beforeStatusChange.get("current_balance"))
                .containsEntry("deleted_date", beforeStatusChange.get("deleted_date"));
        }

        var sharedAccountBefore = jdbcTemplate.queryForMap(
            accountStatusSql, sharedAccountId, sharedLedgerId
        );

        var deletedAccountBefore = jdbcTemplate.queryForMap(
            accountStatusSql, deletedAccountId, ledgerId
        );

        assertThat(sharedAccountBefore).containsEntry("is_active", true);
        assertThat(deletedAccountBefore.get("deleted_date")).isNotNull();

        // 帳戶與帳本確實屬於共享工作區，但 VIEWER 沒有狀態異動權限。
        mockMvc.perform(
                post(accountDetailPath + "/deactivate",
                    joinedWorkspaceId, sharedLedgerId, sharedAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        // OWNER 有權限，但已軟刪除的帳戶不在操作範圍內。
        mockMvc.perform(
                post(accountDetailPath + "/activate",
                    workspaceId.longValue(), ledgerId, deletedAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        entityManager.flush();

        assertThat(jdbcTemplate.queryForMap(
            accountStatusSql, sharedAccountId, sharedLedgerId
        )).isEqualTo(sharedAccountBefore);

        assertThat(jdbcTemplate.queryForMap(
            accountStatusSql, deletedAccountId, ledgerId
        )).isEqualTo(deletedAccountBefore);

        // 網址指定第二本帳，但 accountId 是第一本帳的「日常現金」。
        mockMvc.perform(
                post(accountDetailPath + "/deactivate",
                    workspaceId.longValue(), secondLedgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        entityManager.flush();

        assertThat(jdbcTemplate.queryForMap(
            accountStatusSql, accountId.longValue(), ledgerId
        ))
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);
    }

    @Test
    void softDeletesInactiveAccountWithoutEntries() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        jdbcTemplate.update("""
            INSERT INTO ledger_types (code, name, is_active, created_date, updated_date)
            VALUES ('INVESTMENT', '投資帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        int insertedAccountTypes = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date, deleted_date
            )
            SELECT lt.id, ac.id, fixture.code, fixture.name, FALSE,
                fixture.active, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                CASE WHEN fixture.soft_deleted THEN CURRENT_TIMESTAMP ELSE NULL END
            FROM (
                SELECT 'CASHFLOW' AS ledger_code, 'CASH' AS code, '現金' AS name,
                    TRUE AS active, FALSE AS soft_deleted
                UNION ALL SELECT 'CASHFLOW', 'BANK', '銀行存款', TRUE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'INACTIVE', '停用類型', FALSE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'DELETED', '軟刪除類型', TRUE, TRUE
                UNION ALL SELECT 'INVESTMENT', 'STOCK', '股票', TRUE, FALSE
            ) fixture
            JOIN ledger_types lt ON lt.code = fixture.ledger_code
            JOIN account_classes ac ON ac.code = 'ASSET'
            """);

        assertThat(insertedAccountTypes).isEqualTo(5);

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        int insertedPermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_CREATE', '建立帳戶', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedPermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_CREATE");

        Long accountTypeId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_types WHERE ledger_type_id = ? AND code = 'CASH'
            """, Long.class, ledgerReference.ledgerTypeId());

        Long currencyId = ledgerReference.currencyId();

        insertChartOfAccount(
            workspaceId.longValue(), "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        String accountRequest = """
            {
            "accountTypeId": %d,
            "currencyId": %d,
            "name": "日常現金"
            }
            """.formatted(accountTypeId, currencyId);

        String accountResponse = mockMvc.perform(
                post(PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts",
                    workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(accountRequest)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value("日常現金"))
            .andExpect(jsonPath("$.accountType.code").value("CASH"))
            .andExpect(jsonPath("$.currency.code").value("TWD"))
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number accountId = JsonPath.read(accountResponse, "$.id");
        entityManager.flush();

        int insertedPermissions = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_DELETE', '軟刪除帳戶', TRUE
            FROM workspace_permission_types WHERE code = 'ACCOUNT'
            UNION ALL
            SELECT id, 'ACCOUNT_READ', '查看帳戶', TRUE
            FROM workspace_permission_types WHERE code = 'ACCOUNT'
            UNION ALL
            SELECT id, 'ACCOUNT_STATUS_UPDATE', '變更帳戶啟用狀態', TRUE
            FROM workspace_permission_types WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedPermissions).isEqualTo(3);
        grantWorkspacePermission("OWNER", "ACCOUNT_DELETE");
        grantWorkspacePermission("OWNER", "ACCOUNT_READ");
        grantWorkspacePermission("OWNER", "ACCOUNT_STATUS_UPDATE");

        String accountPath = PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts";
        String accountDetailPath = accountPath + "/{accountId}";

        mockMvc.perform(
                delete(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ACCOUNT_MUST_BE_INACTIVE"));

        entityManager.flush();

        var accountAfterRejectedDelete = jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM accounts
            WHERE id = ? AND ledger_id = ?
            """, accountId.longValue(), ledgerId);

        assertThat(accountAfterRejectedDelete)
            .containsEntry("is_active", true)
            .containsEntry("deleted_date", null);

        // 先把帳戶停用，符合軟刪除條件。
        mockMvc.perform(
                post(accountDetailPath + "/deactivate",
                    workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        mockMvc.perform(
                get(accountPath, workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].name").value("日常現金"))
            .andExpect(jsonPath("$[0].active").value(false));

        mockMvc.perform(
                delete(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
            )
            .andExpect(status().isUnauthorized());

        mockMvc.perform(
                delete(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();

        var deletedAccount = jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM accounts
            WHERE id = ? AND ledger_id = ?
            """, accountId.longValue(), ledgerId);

        assertThat(deletedAccount).containsEntry("is_active", false);
        assertThat(deletedAccount.get("deleted_date")).isNotNull();

        mockMvc.perform(
                get(accountPath, workspaceId.longValue(), ledgerId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(0));

        mockMvc.perform(
                get(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        mockMvc.perform(
                post(accountDetailPath + "/activate",
                    workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        mockMvc.perform(
                delete(accountDetailPath, workspaceId.longValue(), ledgerId, accountId.longValue())
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        entityManager.flush();

        var accountAfterDeleteRetry = jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM accounts
            WHERE id = ? AND ledger_id = ?
            """, accountId.longValue(), ledgerId);

        assertThat(accountAfterDeleteRetry).isEqualTo(deletedAccount);
    }

    @Test
    void rejectsDeletingInactiveAccountsWithNonzeroBalances() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        jdbcTemplate.update("""
            INSERT INTO ledger_types (code, name, is_active, created_date, updated_date)
            VALUES ('INVESTMENT', '投資帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        int insertedAccountTypes = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date, deleted_date
            )
            SELECT lt.id, ac.id, fixture.code, fixture.name, FALSE,
                fixture.active, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                CASE WHEN fixture.soft_deleted THEN CURRENT_TIMESTAMP ELSE NULL END
            FROM (
                SELECT 'CASHFLOW' AS ledger_code, 'CASH' AS code, '現金' AS name,
                    TRUE AS active, FALSE AS soft_deleted
                UNION ALL SELECT 'CASHFLOW', 'BANK', '銀行存款', TRUE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'INACTIVE', '停用類型', FALSE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'DELETED', '軟刪除類型', TRUE, TRUE
                UNION ALL SELECT 'INVESTMENT', 'STOCK', '股票', TRUE, FALSE
            ) fixture
            JOIN ledger_types lt ON lt.code = fixture.ledger_code
            JOIN account_classes ac ON ac.code = 'ASSET'
            """);

        assertThat(insertedAccountTypes).isEqualTo(5);

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        Long accountTypeId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_types WHERE ledger_type_id = ? AND code = 'CASH'
            """, Long.class, ledgerReference.ledgerTypeId());

        Long currencyId = ledgerReference.currencyId();

        int insertedDeletePermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_DELETE', '軟刪除帳戶', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedDeletePermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_DELETE");

        String accountDetailPath = PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts/{accountId}";

        long cashChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        int insertedBalanceAccounts = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active,
                created_date, updated_date
            )
            VALUES (?, ?, ?, ?, '目前餘額非零', 100, FALSE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, ledgerId, accountTypeId, cashChartOfAccountId, currencyId);

        assertThat(insertedBalanceAccounts).isEqualTo(1);

        Long balanceAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = ?
            """, Long.class, ledgerId, "目前餘額非零");

        mockMvc.perform(
                delete(accountDetailPath, workspaceId.longValue(), ledgerId, balanceAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ACCOUNT_BALANCE_NOT_ZERO"));

        entityManager.flush();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM accounts
            WHERE id = ? AND ledger_id = ?
            """, balanceAccountId, ledgerId))
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsDeletingInactiveAccountsReferencedByEntries() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        jdbcTemplate.update("""
            INSERT INTO ledger_types (code, name, is_active, created_date, updated_date)
            VALUES ('INVESTMENT', '投資帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        int insertedAccountTypes = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date, deleted_date
            )
            SELECT lt.id, ac.id, fixture.code, fixture.name, FALSE,
                fixture.active, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                CASE WHEN fixture.soft_deleted THEN CURRENT_TIMESTAMP ELSE NULL END
            FROM (
                SELECT 'CASHFLOW' AS ledger_code, 'CASH' AS code, '現金' AS name,
                    TRUE AS active, FALSE AS soft_deleted
                UNION ALL SELECT 'CASHFLOW', 'BANK', '銀行存款', TRUE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'INACTIVE', '停用類型', FALSE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'DELETED', '軟刪除類型', TRUE, TRUE
                UNION ALL SELECT 'INVESTMENT', 'STOCK', '股票', TRUE, FALSE
            ) fixture
            JOIN ledger_types lt ON lt.code = fixture.ledger_code
            JOIN account_classes ac ON ac.code = 'ASSET'
            """);

        assertThat(insertedAccountTypes).isEqualTo(5);

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        Long accountTypeId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_types WHERE ledger_type_id = ? AND code = 'CASH'
            """, Long.class, ledgerReference.ledgerTypeId());

        Long currencyId = ledgerReference.currencyId();

        int insertedDeletePermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_DELETE', '軟刪除帳戶', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedDeletePermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_DELETE");

        String accountDetailPath = PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts/{accountId}";

        long cashChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active, created_date, updated_date
            )
            VALUES (?, ?, ?, ?, '有正式分錄的帳戶', 0, FALSE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, ledgerId, accountTypeId, cashChartOfAccountId, currencyId);

        Long referencedAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = ?
            """, Long.class, ledgerId, "有正式分錄的帳戶");

        jdbcTemplate.update("""
            INSERT INTO transaction_source_types (
                code, name, is_active, created_date, updated_date
            )
            VALUES ('MANUAL', '手動', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_sources (
                transaction_source_type_id, is_active, created_date, updated_date
            )
            SELECT id, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM transaction_source_types
            WHERE code = 'MANUAL'
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_statuses (
                code, name, is_active, created_date, updated_date
            )
            VALUES ('DRAFT', '草稿', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_types (
                ledger_type_id, code, name, direction, affects_balance,
                is_active, created_date, updated_date
            )
            SELECT ledger_type_id, 'TEST_INCOME', '測試收入', 1, TRUE,
                TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM ledgers
            WHERE id = ?
            """, ledgerId);

        int insertedJournals = jdbcTemplate.update("""
            INSERT INTO journal_entries (
                user_id, transaction_source_id, transaction_status_id, currency_id,
                journal_number, transaction_date, created_date, updated_date
            )
            SELECT l.created_by_user_id, s.id, st.id, l.base_currency_id,
                'TEST-DELETE-REF', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM ledgers l
            CROSS JOIN transaction_sources s
            JOIN transaction_source_types s_type ON s_type.id = s.transaction_source_type_id
            CROSS JOIN transaction_statuses st
            WHERE l.id = ? AND s_type.code = 'MANUAL' AND st.code = 'DRAFT'
            """, ledgerId);

        assertThat(insertedJournals).isEqualTo(1);

        int insertedEntries = jdbcTemplate.update("""
            INSERT INTO transaction_entries (
                journal_entry_id, line_number, account_id,
                chart_of_account_id, transaction_type_id,
                debit_amount, credit_amount, created_date, updated_date
            )
            SELECT j.id, 1, a.id, a.chart_of_account_id, t.id,
                100, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM journal_entries j
            CROSS JOIN transaction_types t
            JOIN ledgers l ON l.ledger_type_id = t.ledger_type_id
            JOIN accounts a ON a.ledger_id = l.id
            WHERE j.journal_number = 'TEST-DELETE-REF'
            AND t.code = 'TEST_INCOME'
            AND l.id = ?
            AND a.id = ?
            """, ledgerId, referencedAccountId);

        assertThat(insertedEntries).isEqualTo(1);

        mockMvc.perform(
                delete(accountDetailPath, workspaceId.longValue(), ledgerId, referencedAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ACCOUNT_HAS_ENTRIES"));

        entityManager.flush();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date FROM accounts WHERE id = ? AND ledger_id = ?
            """, referencedAccountId, ledgerId))
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);

        jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active, created_date, updated_date
            )
            VALUES (?, ?, ?, ?, '只有週期分錄的帳戶', 0, FALSE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, ledgerId, accountTypeId, cashChartOfAccountId, currencyId);

        Long recurringAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = ?
            """, Long.class, ledgerId, "只有週期分錄的帳戶");

        jdbcTemplate.update("""
            INSERT INTO flow_types (code, name, is_active, created_date, updated_date)
            VALUES ('PAYMENT', '付款', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO frequencies (code, name, is_active, created_date, updated_date)
            VALUES ('MONTHLY', '每月', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO flow_frequencies (
                flow_type_id, frequency_id, code, name, is_active, created_date, updated_date
            )
            SELECT ft.id, f.id, 'MONTHLY_PAYMENT', '每月付款',
                TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM flow_types ft
            CROSS JOIN frequencies f
            WHERE ft.code = 'PAYMENT' AND f.code = 'MONTHLY'
            """);

        int insertedRecurringJournals = jdbcTemplate.update("""
            INSERT INTO recurring_journal_entries (
                user_id, transaction_source_id, generated_transaction_status_id,
                currency_id, recurrence_frequency_id, name, start_date,
                is_active, created_date, updated_date
            )
            SELECT l.created_by_user_id, s.id, st.id, l.base_currency_id, ff.id,
                '刪除限制測試範本', CURRENT_DATE, FALSE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM ledgers l
            CROSS JOIN transaction_sources s
            JOIN transaction_source_types s_type ON s_type.id = s.transaction_source_type_id
            CROSS JOIN transaction_statuses st
            CROSS JOIN flow_frequencies ff
            WHERE l.id = ? AND s_type.code = 'MANUAL'
            AND st.code = 'DRAFT' AND ff.code = 'MONTHLY_PAYMENT'
            """, ledgerId);

        assertThat(insertedRecurringJournals).isEqualTo(1);

        int insertedRecurringEntries = jdbcTemplate.update("""
            INSERT INTO recurring_transaction_entries (
                recurring_journal_entry_id, line_number, account_id, transaction_type_id,
                debit_amount, credit_amount, created_date, updated_date
            )
            SELECT j.id, 1, ?, t.id, 100, 0, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM recurring_journal_entries j
            CROSS JOIN transaction_types t
            JOIN ledgers l ON l.ledger_type_id = t.ledger_type_id
            WHERE j.name = '刪除限制測試範本'
            AND t.code = 'TEST_INCOME'
            AND l.id = ?
            """, recurringAccountId, ledgerId);

        assertThat(insertedRecurringEntries).isEqualTo(1);

        mockMvc.perform(
                delete(accountDetailPath, workspaceId.longValue(), ledgerId, recurringAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ACCOUNT_HAS_ENTRIES"));

        entityManager.flush();

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date FROM accounts WHERE id = ? AND ledger_id = ?
            """, recurringAccountId, ledgerId))
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);
    }

    @Test
    void rejectsDeletingAccountsWithoutPermissionOrFromWrongLedger() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        jdbcTemplate.update("""
            INSERT INTO ledger_types (code, name, is_active, created_date, updated_date)
            VALUES ('INVESTMENT', '投資帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        int insertedAccountTypes = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date, deleted_date
            )
            SELECT lt.id, ac.id, fixture.code, fixture.name, FALSE,
                fixture.active, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP,
                CASE WHEN fixture.soft_deleted THEN CURRENT_TIMESTAMP ELSE NULL END
            FROM (
                SELECT 'CASHFLOW' AS ledger_code, 'CASH' AS code, '現金' AS name,
                    TRUE AS active, FALSE AS soft_deleted
                UNION ALL SELECT 'CASHFLOW', 'BANK', '銀行存款', TRUE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'INACTIVE', '停用類型', FALSE, FALSE
                UNION ALL SELECT 'CASHFLOW', 'DELETED', '軟刪除類型', TRUE, TRUE
                UNION ALL SELECT 'INVESTMENT', 'STOCK', '股票', TRUE, FALSE
            ) fixture
            JOIN ledger_types lt ON lt.code = fixture.ledger_code
            JOIN account_classes ac ON ac.code = 'ASSET'
            """);

        assertThat(insertedAccountTypes).isEqualTo(5);

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        Long accountTypeId = jdbcTemplate.queryForObject("""
            SELECT id FROM account_types WHERE ledger_type_id = ? AND code = 'CASH'
            """, Long.class, ledgerReference.ledgerTypeId());

        Long currencyId = ledgerReference.currencyId();

        int insertedDeletePermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_DELETE', '軟刪除帳戶', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedDeletePermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_DELETE");

        String accountDetailPath = PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts/{accountId}";

        var sharedFixture = createSharedWorkspaceFixture();
        Long joinedWorkspaceId = sharedFixture.joinedWorkspaceId();

        int insertedPermissionTestLedgers = jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            SELECT workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                '刪除測試第二本帳', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM ledgers WHERE id = ?
            UNION ALL
            SELECT ?, u.id, l.ledger_type_id, l.base_currency_id,
                '刪除測試共享帳本', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM ledgers l
            CROSS JOIN users u
            WHERE l.id = ? AND u.email = 'other@example.com'
            """, ledgerId, joinedWorkspaceId, ledgerId);

        assertThat(insertedPermissionTestLedgers).isEqualTo(2);

        Long secondLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "刪除測試第二本帳");

        Long sharedLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, joinedWorkspaceId, "刪除測試共享帳本");

        long cashChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        long sharedCashChartOfAccountId = insertChartOfAccount(
            joinedWorkspaceId, "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        int insertedPermissionTestAccounts = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active, created_date, updated_date
            )
            VALUES
                (?, ?, ?, ?, '原帳本待刪帳戶', 0, FALSE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
                (?, ?, ?, ?, '共享帳本待刪帳戶', 0, FALSE,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """,
            ledgerId, accountTypeId, cashChartOfAccountId, currencyId,
            sharedLedgerId, accountTypeId, sharedCashChartOfAccountId, currencyId
        );

        assertThat(insertedPermissionTestAccounts).isEqualTo(2);

        Long ownDeleteTargetId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = ?
            """, Long.class, ledgerId, "原帳本待刪帳戶");

        Long sharedDeleteTargetId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = ?
            """, Long.class, sharedLedgerId, "共享帳本待刪帳戶");

        mockMvc.perform(
                delete(accountDetailPath, joinedWorkspaceId, sharedLedgerId, sharedDeleteTargetId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        mockMvc.perform(
                delete(accountDetailPath, workspaceId.longValue(), secondLedgerId, ownDeleteTargetId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        entityManager.flush();

        Long remainingAccounts = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM accounts
            WHERE id IN (?, ?) AND is_active = FALSE AND deleted_date IS NULL
            """, Long.class, ownDeleteTargetId, sharedDeleteTargetId);

        assertThat(remainingAccounts).isEqualTo(2L);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void reusesOpeningEquityAccountByLedgerAndCurrency(boolean softDeleted)
        throws Exception {
            String authorization = "Bearer " + login();
            var ledgerReference = createLedgerReferenceFixture();

            String response = mockMvc.perform(
                    post(PATH)
                        .header(HttpHeaders.AUTHORIZATION, authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_REQUEST)
                )
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();

            Number workspaceId = JsonPath.read(response, "$.id");

            jdbcTemplate.update("""
                INSERT INTO ledgers (
                    workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                    name, is_active, is_archived, archived_date, created_date, updated_date
                )
                SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                    NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                FROM users
                WHERE email = ?
                """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
                ledgerReference.currencyId(), "test@example.com");

            Long ledgerId = jdbcTemplate.queryForObject("""
                SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
                """, Long.class, workspaceId.longValue(), "待刪除帳本");

            int insertedOpeningEquityType = jdbcTemplate.update("""
                INSERT INTO account_types (
                    ledger_type_id, account_class_id, code, name, is_contra,
                    is_active, created_date, updated_date
                )
                SELECT ?, id, 'OPENING_BALANCE_EQUITY', '期初餘額權益', FALSE,
                    TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
                FROM account_classes
                WHERE code = 'EQUITY'
                """, ledgerReference.ledgerTypeId());

            assertThat(insertedOpeningEquityType).isEqualTo(1);

            insertChartOfAccount(
                workspaceId.longValue(),
                "EQUITY",
                "OPENING_BALANCE_EQUITY",
                "期初餘額權益"
            );

            jdbcTemplate.update("""
                INSERT INTO currencies (
                    code, name, is_fiat, is_crypto, created_date, updated_date
                )
                VALUES ('USD', '美元', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """);

            Long usdCurrencyId = jdbcTemplate.queryForObject(
                "SELECT id FROM currencies WHERE code = 'USD'", Long.class
            );

            Long twdCurrencyId = ledgerReference.currencyId();

            var firstTwdAccount = openingEquityAccountService.getOrCreateOpeningEquityAccount(
                workspaceId.longValue(), ledgerId, twdCurrencyId
            );

            assertThat(firstTwdAccount.getId()).isNotNull();
            entityManager.flush();
            entityManager.clear();

            var secondTwdAccount = openingEquityAccountService.getOrCreateOpeningEquityAccount(
                workspaceId.longValue(), ledgerId, twdCurrencyId
            );

            var usdAccount = openingEquityAccountService.getOrCreateOpeningEquityAccount(
                workspaceId.longValue(), ledgerId, usdCurrencyId
            );

            assertThat(secondTwdAccount.getId()).isEqualTo(firstTwdAccount.getId());
            assertThat(usdAccount.getId()).isNotNull().isNotEqualTo(firstTwdAccount.getId());

            entityManager.flush();

            var savedCurrencyIds = jdbcTemplate.queryForList("""
                SELECT a.currency_id
                FROM accounts a
                JOIN account_types t ON t.id = a.account_type_id
                WHERE a.ledger_id = ? AND t.code = 'OPENING_BALANCE_EQUITY'
                """, Long.class, ledgerId);

            assertThat(savedCurrencyIds).containsExactlyInAnyOrder(twdCurrencyId, usdCurrencyId);

            Long twdAccountId = firstTwdAccount.getId();

            int updatedAccounts = jdbcTemplate.update("""
                UPDATE accounts
                SET is_active = ?,
                    deleted_date = CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE NULL END
                WHERE id = ? AND ledger_id = ?
                """, softDeleted, softDeleted, twdAccountId, ledgerId);

            assertThat(updatedAccounts).isEqualTo(1);
            entityManager.clear();

            assertThatThrownBy(() ->
                openingEquityAccountService.getOrCreateOpeningEquityAccount(
                    workspaceId.longValue(), ledgerId, twdCurrencyId
                )
            ).isInstanceOfSatisfying(BusinessException.class, exception ->
                assertThat(exception.getCode()).isEqualTo("OPENING_EQUITY_ACCOUNT_UNAVAILABLE")
            );

            var remainingTwdAccountIds = jdbcTemplate.queryForList("""
                SELECT a.id
                FROM accounts a
                JOIN account_types t ON t.id = a.account_type_id
                WHERE a.ledger_id = ?
                AND a.currency_id = ?
                AND t.code = 'OPENING_BALANCE_EQUITY'
                """, Long.class, ledgerId, twdCurrencyId);

            assertThat(remainingTwdAccountIds).containsExactly(twdAccountId);

            var accountAfterRejection = jdbcTemplate.queryForMap("""
                SELECT is_active, deleted_date
                FROM accounts
                WHERE id = ? AND ledger_id = ?
                """, twdAccountId, ledgerId);

            assertThat(accountAfterRejection).containsEntry("is_active", softDeleted);

            if (softDeleted) {
                assertThat(accountAfterRejection.get("deleted_date")).isNotNull();
            } else {
                assertThat(accountAfterRejection.get("deleted_date")).isNull();
            }
    }

    @Test
    void rejectsOpeningEquityAccountWhenDefaultNameIsTaken() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        int insertedOpeningEquityType = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'OPENING_BALANCE_EQUITY', '期初餘額權益', FALSE,
                TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes
            WHERE code = 'EQUITY'
            """, ledgerReference.ledgerTypeId());

        assertThat(insertedOpeningEquityType).isEqualTo(1);

        // 同樣屬於 EQUITY，但不是系統專用的期初權益類型。
        int insertedOtherType = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'GENERAL_EQUITY', '一般權益', FALSE,
                TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes
            WHERE code = 'EQUITY'
            """, ledgerReference.ledgerTypeId());

        assertThat(insertedOtherType).isEqualTo(1);

        String reservedName = "期初餘額權益 (TWD)";

        long generalEquityChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "EQUITY", "GENERAL_EQUITY", "一般權益"
        );

        int insertedAccounts = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active, created_date, updated_date
            )
            SELECT ?, id, ?, ?, ?, 0, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_types
            WHERE ledger_type_id = ? AND code = 'GENERAL_EQUITY'
            """, ledgerId, generalEquityChartOfAccountId,
            ledgerReference.currencyId(), reservedName, ledgerReference.ledgerTypeId());

        assertThat(insertedAccounts).isEqualTo(1);

        assertThatThrownBy(() ->
            openingEquityAccountService.getOrCreateOpeningEquityAccount(
                workspaceId.longValue(), ledgerId, ledgerReference.currencyId()
            )
        ).isInstanceOfSatisfying(BusinessException.class, exception ->
            assertThat(exception.getCode()).isEqualTo("OPENING_EQUITY_NAME_CONFLICT")
        );

        entityManager.flush();

        var remainingAccountTypes = jdbcTemplate.queryForList("""
            SELECT t.code
            FROM accounts a
            JOIN account_types t ON t.id = a.account_type_id
            WHERE a.ledger_id = ?
            """, String.class, ledgerId);

        assertThat(remainingAccountTypes).containsExactly("GENERAL_EQUITY");    
    }

    @Test
    void postsOpeningBalanceForCashAccount() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        int insertedOpeningEquityType = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'OPENING_BALANCE_EQUITY', '期初餘額權益', FALSE,
                TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes
            WHERE code = 'EQUITY'
            """, ledgerReference.ledgerTypeId());

        assertThat(insertedOpeningEquityType).isEqualTo(1);

        Long userId = jdbcTemplate.queryForObject(
            "SELECT id FROM users WHERE email = 'test@example.com'", Long.class
        );
        Long currencyId = ledgerReference.currencyId();

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_OPENING_BALANCE_POST', '期初餘額入帳', TRUE
            FROM workspace_permission_types WHERE code = 'ACCOUNT'
            """);

        grantWorkspacePermission("OWNER", "ACCOUNT_OPENING_BALANCE_POST");

        jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'CASH', '現金', FALSE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes WHERE code = 'ASSET'
            """, ledgerReference.ledgerTypeId());

        long cashChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        insertChartOfAccount(
            workspaceId.longValue(), "EQUITY", "OPENING_BALANCE_EQUITY", "期初餘額權益"
        );

        int insertedAccountCount = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '期初測試現金', 0, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_types
            WHERE ledger_type_id = ? AND code = 'CASH'
            """, ledgerId, cashChartOfAccountId, currencyId,
            ledgerReference.ledgerTypeId());

        assertThat(insertedAccountCount).isEqualTo(1);

        Long accountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = '期初測試現金'
            """, Long.class, ledgerId);

        jdbcTemplate.update("""
            INSERT INTO transaction_source_types (
                code, name, is_active, created_date, updated_date
            )
            VALUES ('MANUAL', '手動輸入', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_sources (
                transaction_source_type_id, is_active, created_date, updated_date
            )
            SELECT id, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM transaction_source_types WHERE code = 'MANUAL'
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_statuses (
                code, name, is_active, created_date, updated_date
            )
            VALUES ('POSTED', '已入帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_types (
                ledger_type_id, code, name, direction, affects_balance,
                is_active, created_date, updated_date
            )
            VALUES (?, 'OPENING_BALANCE', '期初入帳', 0, TRUE,
                    TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, ledgerReference.ledgerTypeId());

        BigDecimal amount = new BigDecimal("1000");

        accountOpeningBalanceService.postOpeningBalance(
            userId, workspaceId.longValue(), ledgerId, accountId,
            new PostAccountOpeningBalanceRequest(amount, LocalDate.of(2026, 12, 1))
        );

        entityManager.flush();

        Long journalEntryId = jdbcTemplate.queryForObject("""
            SELECT ob.journal_entry_id
            FROM account_opening_balances ob
            JOIN journal_entries j ON j.id = ob.journal_entry_id
            JOIN transaction_statuses s ON s.id = j.transaction_status_id
            WHERE ob.account_id = ? AND s.code = 'POSTED' AND j.posted_date IS NOT NULL
            """, Long.class, accountId);

        Long openingEquityAccountId = jdbcTemplate.queryForObject("""
            SELECT a.id
            FROM accounts a
            JOIN account_types t ON t.id = a.account_type_id
            WHERE a.ledger_id = ? AND a.currency_id = ?
            AND t.code = 'OPENING_BALANCE_EQUITY'
            """, Long.class, ledgerId, currencyId);

        Long totalEntries = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM transaction_entries WHERE journal_entry_id = ?
            """, Long.class, journalEntryId);

        assertThat(totalEntries).isEqualTo(2L);

        Long matchingEntries = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM transaction_entries
            WHERE journal_entry_id = ?
            AND (
                (account_id = ? AND debit_amount = 1000 AND credit_amount = 0)
                OR
                (account_id = ? AND debit_amount = 0 AND credit_amount = 1000)
            )
            """, Long.class, journalEntryId, accountId, openingEquityAccountId);

        assertThat(matchingEntries).isEqualTo(2L);

        var cashChartOfAccountCodes = jdbcTemplate.queryForList("""
            SELECT coa.code
            FROM transaction_entries te
            JOIN chart_of_accounts coa
                ON coa.id = te.chart_of_account_id
            WHERE te.journal_entry_id = ?
            AND coa.workspace_id = ?
            ORDER BY te.line_number
            """, String.class, journalEntryId, workspaceId.longValue());

        assertThat(cashChartOfAccountCodes).containsExactly(
            "CASH_ON_HAND",
            "OPENING_BALANCE_EQUITY"
        );

        String balanceSql = "SELECT current_balance FROM accounts WHERE id = ?";

        assertThat(jdbcTemplate.queryForObject(balanceSql, BigDecimal.class, accountId))
            .isEqualByComparingTo(amount);

        assertThat(jdbcTemplate.queryForObject(
            balanceSql, BigDecimal.class, openingEquityAccountId
        )).isEqualByComparingTo(amount);

        jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'CREDIT_CARD', '信用卡', FALSE, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes WHERE code = 'LIABILITY'
            """, ledgerReference.ledgerTypeId());

        long creditCardChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "LIABILITY",
            "CREDIT_CARD_PAYABLE", "信用卡應付款"
        );

        int insertedCreditCardAccountCount = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '期初測試信用卡', 0, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_types
            WHERE ledger_type_id = ? AND code = 'CREDIT_CARD'
            """, ledgerId, creditCardChartOfAccountId, currencyId,
            ledgerReference.ledgerTypeId());

        assertThat(insertedCreditCardAccountCount).isEqualTo(1);

        Long creditCardAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = '期初測試信用卡'
            """, Long.class, ledgerId);

        BigDecimal debtAmount = new BigDecimal("3000");

        Long originalEquityChartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT chart_of_account_id
            FROM accounts
            WHERE id = ?
            """, Long.class, openingEquityAccountId);

        // 建立同屬 EQUITY，但用途不同的科目。
        long generalEquityChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(),
            "EQUITY",
            "GENERAL_EQUITY",
            "一般權益"
        );

        // 模擬期初權益帳戶被錯誤綁定至一般權益科目。
        int updatedEquityAccountCount = jdbcTemplate.update("""
            UPDATE accounts
            SET chart_of_account_id = ?
            WHERE id = ?
            """, generalEquityChartOfAccountId, openingEquityAccountId);

        assertThat(updatedEquityAccountCount).isEqualTo(1);

        entityManager.flush();
        entityManager.clear();

        // 嘗試執行信用卡期初入帳。
        assertThatThrownBy(() ->
            accountOpeningBalanceService.postOpeningBalance(
                userId,
                workspaceId.longValue(),
                ledgerId,
                creditCardAccountId,
                new PostAccountOpeningBalanceRequest(
                    debtAmount,
                    LocalDate.of(2026, 12, 1)
                )
            )
        ).isInstanceOfSatisfying(
            BusinessException.class,
            exception -> assertThat(exception.getCode())
                .isEqualTo("OPENING_EQUITY_CHART_OF_ACCOUNT_UNAVAILABLE")
        );

        // 信用卡沒有新增期初入帳紀錄。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM account_opening_balances
            WHERE account_id = ?
            """, Long.class, creditCardAccountId))
            .isZero();

        // 只保留原本現金入帳的傳票及兩筆分錄。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM journal_entries
            """, Long.class))
            .isEqualTo(1L);

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM transaction_entries
            """, Long.class))
            .isEqualTo(2L);

        // 確認信用卡與期初權益帳戶的餘額沒有異動。
        assertThat(jdbcTemplate.queryForObject(
            balanceSql, BigDecimal.class, creditCardAccountId
        )).isEqualByComparingTo(BigDecimal.ZERO);

        assertThat(jdbcTemplate.queryForObject(
            balanceSql, BigDecimal.class, openingEquityAccountId
        )).isEqualByComparingTo(amount);

        // 恢復正確的期初權益科目關聯。
        jdbcTemplate.update("""
            UPDATE accounts
            SET chart_of_account_id = ?
            WHERE id = ?
            """, originalEquityChartOfAccountId, openingEquityAccountId);

        entityManager.flush();
        entityManager.clear();

        accountOpeningBalanceService.postOpeningBalance(
            userId, workspaceId.longValue(), ledgerId, creditCardAccountId,
            new PostAccountOpeningBalanceRequest(debtAmount, LocalDate.of(2026, 12, 1))
        );

        entityManager.flush();

        Long creditCardJournalId = jdbcTemplate.queryForObject("""
            SELECT journal_entry_id FROM account_opening_balances WHERE account_id = ?
            """, Long.class, creditCardAccountId);

        var creditCardChartOfAccountCodes = jdbcTemplate.queryForList("""
            SELECT coa.code
            FROM transaction_entries te
            JOIN chart_of_accounts coa
                ON coa.id = te.chart_of_account_id
            WHERE te.journal_entry_id = ?
            AND coa.workspace_id = ?
            ORDER BY te.line_number
            """, String.class, creditCardJournalId, workspaceId.longValue());

        assertThat(creditCardChartOfAccountCodes).containsExactly(
            "CREDIT_CARD_PAYABLE",
            "OPENING_BALANCE_EQUITY"
        );

        Long creditCardEntryCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM transaction_entries WHERE journal_entry_id = ?
            """, Long.class, creditCardJournalId);

        assertThat(creditCardEntryCount).isEqualTo(2L);

        Long matchingCreditCardEntries = jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM transaction_entries
            WHERE journal_entry_id = ?
            AND (
                (account_id = ? AND debit_amount = 0 AND credit_amount = ?)
                OR
                (account_id = ? AND debit_amount = ? AND credit_amount = 0)
            )
            """, Long.class, creditCardJournalId,
            creditCardAccountId, debtAmount, openingEquityAccountId, debtAmount);

        assertThat(matchingCreditCardEntries).isEqualTo(2L);

        assertThat(jdbcTemplate.queryForObject(
            balanceSql, BigDecimal.class, creditCardAccountId
        )).isEqualByComparingTo(debtAmount);

        assertThat(jdbcTemplate.queryForObject(
            balanceSql, BigDecimal.class, openingEquityAccountId
        )).isEqualByComparingTo(amount.subtract(debtAmount));

        assertThat(jdbcTemplate.queryForObject(
            balanceSql, BigDecimal.class, accountId
        )).isEqualByComparingTo(amount);

        String journalCountSql = "SELECT COUNT(*) FROM journal_entries";
        String entryCountSql = "SELECT COUNT(*) FROM transaction_entries";

        Long journalCountBeforeRetry = jdbcTemplate.queryForObject(journalCountSql, Long.class);
        Long entryCountBeforeRetry = jdbcTemplate.queryForObject(entryCountSql, Long.class);

        assertThatThrownBy(() ->
            accountOpeningBalanceService.postOpeningBalance(
                userId, workspaceId.longValue(), ledgerId, accountId,
                new PostAccountOpeningBalanceRequest(
                    new BigDecimal("2000"), LocalDate.of(2026, 12, 1)
                )
            )
        ).isInstanceOfSatisfying(BusinessException.class, exception ->
            assertThat(exception.getCode()).isEqualTo("OPENING_BALANCE_ALREADY_POSTED")
        );

        assertThat(jdbcTemplate.queryForObject(journalCountSql, Long.class))
            .isEqualTo(journalCountBeforeRetry);
        assertThat(jdbcTemplate.queryForObject(entryCountSql, Long.class))
            .isEqualTo(entryCountBeforeRetry);

        assertThat(jdbcTemplate.queryForObject("""
            SELECT journal_entry_id FROM account_opening_balances WHERE account_id = ?
            """, Long.class, accountId))
            .isEqualTo(journalEntryId);

        assertThat(jdbcTemplate.queryForObject(balanceSql, BigDecimal.class, accountId))
            .isEqualByComparingTo(amount);

        assertThat(jdbcTemplate.queryForObject(
            balanceSql, BigDecimal.class, openingEquityAccountId
        )).isEqualByComparingTo(amount.subtract(debtAmount));
    }

    @Test
    void postsOpeningBalanceThroughAccountEndpoint() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        int insertedOpeningEquityType = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'OPENING_BALANCE_EQUITY', '期初餘額權益', FALSE,
                TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes
            WHERE code = 'EQUITY'
            """, ledgerReference.ledgerTypeId());

        assertThat(insertedOpeningEquityType).isEqualTo(1);

        Long currencyId = ledgerReference.currencyId();

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_OPENING_BALANCE_POST', '期初餘額入帳', TRUE
            FROM workspace_permission_types WHERE code = 'ACCOUNT'
            """);

        grantWorkspacePermission("OWNER", "ACCOUNT_OPENING_BALANCE_POST");

        jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'CASH', '現金', FALSE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes WHERE code = 'ASSET'
            """, ledgerReference.ledgerTypeId());

        long cashChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        insertChartOfAccount(
            workspaceId.longValue(), "EQUITY", "OPENING_BALANCE_EQUITY", "期初餘額權益"
        );

        jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '期初測試現金', 0, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_types
            WHERE ledger_type_id = ? AND code = 'CASH'
            """, ledgerId, cashChartOfAccountId, currencyId,
            ledgerReference.ledgerTypeId());

        Long accountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = '期初測試現金'
            """, Long.class, ledgerId);

        jdbcTemplate.update("""
            INSERT INTO transaction_source_types (
                code, name, is_active, created_date, updated_date
            )
            VALUES ('MANUAL', '手動輸入', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_sources (
                transaction_source_type_id, is_active, created_date, updated_date
            )
            SELECT id, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM transaction_source_types WHERE code = 'MANUAL'
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_statuses (
                code, name, is_active, created_date, updated_date
            )
            VALUES ('POSTED', '已入帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_types (
                ledger_type_id, code, name, direction, affects_balance,
                is_active, created_date, updated_date
            )
            VALUES (?, 'OPENING_BALANCE', '期初入帳', 0, TRUE,
                    TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, ledgerReference.ledgerTypeId());

        String openingBalancePath =
            PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts/{accountId}/opening-balance";

        String validRequest = """
            {
            "amount": 1000,
            "openingDate": "2026-12-01"
            }
            """;

        mockMvc.perform(
                get(openingBalancePath, workspaceId.longValue(), ledgerId, accountId)
            )
            .andExpect(status().isUnauthorized());

        mockMvc.perform(
                get(openingBalancePath, workspaceId.longValue(), ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden());

        jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_BALANCE_READ', '查看帳戶餘額', TRUE
            FROM workspace_permission_types
            WHERE code = 'ACCOUNT'
            """);

        grantWorkspacePermission("OWNER", "ACCOUNT_BALANCE_READ");

        mockMvc.perform(
                get(openingBalancePath, workspaceId.longValue(), ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("OPENING_BALANCE_NOT_FOUND"));

        mockMvc.perform(
                post(openingBalancePath, workspaceId.longValue(), ledgerId, accountId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(validRequest)
            )
            .andExpect(status().isUnauthorized());

        mockMvc.perform(
                post(openingBalancePath, workspaceId.longValue(), ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "amount": 0,
                        "openingDate": "2026-12-01"
                        }
                        """)
            )
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
            .andExpect(jsonPath("$.fieldErrors[*].field").value(
                org.hamcrest.Matchers.hasItem("amount")
            ));

        String openingBalanceCountSql =
            "SELECT COUNT(*) FROM account_opening_balances WHERE account_id = ?";

        assertThat(jdbcTemplate.queryForObject(openingBalanceCountSql, Long.class, accountId))
            .isZero();

        // 模擬科目已停用，但帳戶仍然啟用的異常資料。
        int deactivatedChartOfAccountCount = jdbcTemplate.update("""
            UPDATE chart_of_accounts
            SET is_active = FALSE
            WHERE id = (
                SELECT chart_of_account_id
                FROM accounts
                WHERE id = ?
            )
            """, accountId);

        assertThat(deactivatedChartOfAccountCount).isEqualTo(1);

        entityManager.flush();
        entityManager.clear();

        // 科目不可用，不得進行期初入帳。
        mockMvc.perform(
                post(openingBalancePath,
                    workspaceId.longValue(), ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(validRequest)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_UNAVAILABLE"));

        entityManager.flush();
        entityManager.clear();

        // 確認沒有建立期初入帳紀錄。
        assertThat(jdbcTemplate.queryForObject(
            openingBalanceCountSql, Long.class, accountId
        )).isZero();

        // 確認沒有新增會計傳票。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM journal_entries
            """, Long.class))
            .isZero();

        // 確認沒有新增交易分錄。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*) FROM transaction_entries
            """, Long.class))
            .isZero();

        // 確認帳戶餘額沒有異動。
        assertThat(jdbcTemplate.queryForObject("""
            SELECT current_balance FROM accounts
            WHERE id = ?
            """, BigDecimal.class, accountId))
            .isEqualByComparingTo(BigDecimal.ZERO);

        // 恢復科目啟用，讓原本的成功入帳測試能繼續執行。
        int reactivatedChartOfAccountCount = jdbcTemplate.update("""
            UPDATE chart_of_accounts
            SET is_active = TRUE
            WHERE id = (
                SELECT chart_of_account_id
                FROM accounts
                WHERE id = ?
            )
            """, accountId);

        assertThat(reactivatedChartOfAccountCount).isEqualTo(1);

        entityManager.flush();
        entityManager.clear();

        mockMvc.perform(
                post(openingBalancePath, workspaceId.longValue(), ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(validRequest)
            )
            .andExpect(status().isNoContent());

        entityManager.flush();

        assertThat(jdbcTemplate.queryForObject(openingBalanceCountSql, Long.class, accountId))
            .isEqualTo(1L);

        Long journalEntryId = jdbcTemplate.queryForObject("""
            SELECT journal_entry_id
            FROM account_opening_balances
            WHERE account_id = ?
            """, Long.class, accountId);

        assertThat(journalEntryId).isNotNull();

        mockMvc.perform(
                get(openingBalancePath, workspaceId.longValue(), ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.accountId").value(accountId.longValue()))
            .andExpect(jsonPath("$.journalEntryId").value(journalEntryId.longValue()))
            .andExpect(jsonPath("$.amount").value(1000))
            .andExpect(jsonPath("$.currency.id").value(currencyId.longValue()))
            .andExpect(jsonPath("$.openingDate").value("2026-12-01"));

        var sharedFixture = createSharedWorkspaceFixture();
        Long joinedWorkspaceId = sharedFixture.joinedWorkspaceId();

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '共享期初測試帳本', TRUE, FALSE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = 'other@example.com'
            """, joinedWorkspaceId, ledgerReference.ledgerTypeId(), currencyId);

        Long sharedLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers
            WHERE workspace_id = ? AND name = '共享期初測試帳本'
            """, Long.class, joinedWorkspaceId);

        long sharedCashChartOfAccountId = insertChartOfAccount(
            joinedWorkspaceId, "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active, created_date, updated_date
            )
            SELECT ?, account_type_id, ?, currency_id, '共享期初測試現金',
                0, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM accounts
            WHERE id = ?
            """, sharedLedgerId, sharedCashChartOfAccountId, accountId);

        Long sharedAccountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts
            WHERE ledger_id = ? AND name = '共享期初測試現金'
            """, Long.class, sharedLedgerId);

        // 使用自己的工作區 ID，搭配另一個工作區的帳本與帳戶 ID。
        mockMvc.perform(
                get(
                    openingBalancePath,
                    workspaceId.longValue(),
                    sharedLedgerId,
                    sharedAccountId
                )
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("LEDGER_NOT_FOUND"));

        // 使用自己的工作區與帳本 ID，僅替換成另一個工作區的帳戶 ID。
        mockMvc.perform(
                get(
                    openingBalancePath,
                    workspaceId.longValue(),
                    ledgerId,
                    sharedAccountId
                )
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        mockMvc.perform(
                post(openingBalancePath, joinedWorkspaceId, sharedLedgerId, sharedAccountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(validRequest)
            )
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.code").value("WORKSPACE_PERMISSION_DENIED"));

        entityManager.flush();

        assertThat(jdbcTemplate.queryForObject(openingBalanceCountSql, Long.class, sharedAccountId))
            .isZero();

        assertThat(jdbcTemplate.queryForObject("""
            SELECT current_balance FROM accounts WHERE id = ?
            """, BigDecimal.class, sharedAccountId))
            .isEqualByComparingTo(BigDecimal.ZERO);

        int insertedLedgers = jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, created_date, updated_date
            )
            SELECT workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                '期初入帳測試第二本帳', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM ledgers
            WHERE id = ? AND workspace_id = ?
            """, ledgerId, workspaceId.longValue());

        assertThat(insertedLedgers).isEqualTo(1);

        Long secondLedgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers
            WHERE workspace_id = ? AND name = '期初入帳測試第二本帳'
            """, Long.class, workspaceId.longValue());

        mockMvc.perform(
                post(openingBalancePath, workspaceId.longValue(), secondLedgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(validRequest)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));

        assertThat(jdbcTemplate.queryForObject(openingBalanceCountSql, Long.class, accountId))
            .isEqualTo(1L);

        String openingJournalSql = """
            SELECT journal_entry_id
            FROM account_opening_balances
            WHERE account_id = ?
            """;

        Long originalJournalEntryId = jdbcTemplate.queryForObject(
            openingJournalSql, Long.class, accountId
        );

        String journalCountSql = "SELECT COUNT(*) FROM journal_entries";
        Long journalCountBeforeRetry = jdbcTemplate.queryForObject(journalCountSql, Long.class);

        mockMvc.perform(
                post(openingBalancePath, workspaceId.longValue(), ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""
                        {
                        "amount": 2000,
                        "openingDate": "2026-12-01"
                        }
                        """)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("OPENING_BALANCE_ALREADY_POSTED"));

        assertThat(jdbcTemplate.queryForObject(openingJournalSql, Long.class, accountId))
            .isEqualTo(originalJournalEntryId);

        assertThat(jdbcTemplate.queryForObject(journalCountSql, Long.class))
            .isEqualTo(journalCountBeforeRetry);

        assertThat(jdbcTemplate.queryForObject("""
            SELECT current_balance FROM accounts WHERE id = ?
            """, BigDecimal.class, accountId))
            .isEqualByComparingTo(new BigDecimal("1000"));

        int updatedAccountCount = jdbcTemplate.update("""
            UPDATE accounts
            SET current_balance = ?
            WHERE id = ?
            """, new BigDecimal("750.00"), accountId);

        assertThat(updatedAccountCount).isEqualTo(1);

        mockMvc.perform(
                get(openingBalancePath, workspaceId.longValue(), ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.journalEntryId").value(journalEntryId.longValue()))
            .andExpect(jsonPath("$.amount").value(1000));
    }

    @Test
    void rejectsDeletingZeroBalanceAccountWithOpeningBalance() throws Exception {
        String authorization = "Bearer " + login();
        var ledgerReference = createLedgerReferenceFixture();

        String response = mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(VALID_REQUEST)
            )
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();

        Number workspaceId = JsonPath.read(response, "$.id");

        jdbcTemplate.update("""
            INSERT INTO ledgers (
                workspace_id, created_by_user_id, ledger_type_id, base_currency_id,
                name, is_active, is_archived, archived_date, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '待刪除帳本', TRUE, FALSE,
                NULL, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = ?
            """, workspaceId.longValue(), ledgerReference.ledgerTypeId(),
            ledgerReference.currencyId(), "test@example.com");

        Long ledgerId = jdbcTemplate.queryForObject("""
            SELECT id FROM ledgers WHERE workspace_id = ? AND name = ?
            """, Long.class, workspaceId.longValue(), "待刪除帳本");

        int insertedOpeningEquityType = jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'OPENING_BALANCE_EQUITY', '期初餘額權益', FALSE,
                TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes
            WHERE code = 'EQUITY'
            """, ledgerReference.ledgerTypeId());

        assertThat(insertedOpeningEquityType).isEqualTo(1);

        Long userId = jdbcTemplate.queryForObject(
            "SELECT id FROM users WHERE email = 'test@example.com'", Long.class
        );
        Long currencyId = ledgerReference.currencyId();

        jdbcTemplate.update("""
            INSERT INTO workspace_permission_types (code, name, is_active)
            VALUES ('ACCOUNT', '帳戶管理', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_OPENING_BALANCE_POST', '期初餘額入帳', TRUE
            FROM workspace_permission_types WHERE code = 'ACCOUNT'
            """);

        grantWorkspacePermission("OWNER", "ACCOUNT_OPENING_BALANCE_POST");

        jdbcTemplate.update("""
            INSERT INTO account_types (
                ledger_type_id, account_class_id, code, name, is_contra,
                is_active, created_date, updated_date
            )
            SELECT ?, id, 'CASH', '現金', FALSE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_classes WHERE code = 'ASSET'
            """, ledgerReference.ledgerTypeId());

        long cashChartOfAccountId = insertChartOfAccount(
            workspaceId.longValue(), "ASSET", "CASH_ON_HAND", "庫存現金"
        );

        insertChartOfAccount(
            workspaceId.longValue(), "EQUITY", "OPENING_BALANCE_EQUITY", "期初餘額權益"
        );

        int insertedAccountCount = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active, created_date, updated_date
            )
            SELECT ?, id, ?, ?, '期初測試現金', 0, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_types
            WHERE ledger_type_id = ? AND code = 'CASH'
            """, ledgerId, cashChartOfAccountId, currencyId,
            ledgerReference.ledgerTypeId());

        assertThat(insertedAccountCount).isEqualTo(1);

        Long accountId = jdbcTemplate.queryForObject("""
            SELECT id FROM accounts WHERE ledger_id = ? AND name = '期初測試現金'
            """, Long.class, ledgerId);

        jdbcTemplate.update("""
            INSERT INTO transaction_source_types (
                code, name, is_active, created_date, updated_date
            )
            VALUES ('MANUAL', '手動輸入', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_sources (
                transaction_source_type_id, is_active, created_date, updated_date
            )
            SELECT id, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM transaction_source_types WHERE code = 'MANUAL'
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_statuses (
                code, name, is_active, created_date, updated_date
            )
            VALUES ('POSTED', '已入帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO transaction_types (
                ledger_type_id, code, name, direction, affects_balance,
                is_active, created_date, updated_date
            )
            VALUES (?, 'OPENING_BALANCE', '期初入帳', 0, TRUE,
                    TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """, ledgerReference.ledgerTypeId());

        int insertedDeletePermission = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, 'ACCOUNT_DELETE', '軟刪除帳戶', TRUE
            FROM workspace_permission_types WHERE code = 'ACCOUNT'
            """);

        assertThat(insertedDeletePermission).isEqualTo(1);
        grantWorkspacePermission("OWNER", "ACCOUNT_DELETE");

        accountOpeningBalanceService.postOpeningBalance(
            userId, workspaceId.longValue(), ledgerId, accountId,
            new PostAccountOpeningBalanceRequest(
                new BigDecimal("1000"), LocalDate.of(2026, 12, 1)
            )
        );
        entityManager.flush();

        String openingJournalSql = """
            SELECT journal_entry_id
            FROM account_opening_balances
            WHERE account_id = ?
            """;

        Long originalJournalEntryId =
            jdbcTemplate.queryForObject(openingJournalSql, Long.class, accountId);
        assertThat(originalJournalEntryId).isNotNull();

        // 只為了隔離刪除條件，直接把測試帳戶設為停用、目前餘額為零。
        int updatedAccounts = jdbcTemplate.update("""
            UPDATE accounts
            SET is_active = FALSE, current_balance = 0
            WHERE id = ?
            """, accountId);
        assertThat(updatedAccounts).isEqualTo(1);
        entityManager.clear();

        mockMvc.perform(
                delete(PATH + "/{workspaceId}/ledgers/{ledgerId}/accounts/{accountId}",
                    workspaceId.longValue(), ledgerId, accountId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code").value("ACCOUNT_HAS_OPENING_BALANCE"));

        assertThat(jdbcTemplate.queryForMap("""
            SELECT is_active, deleted_date
            FROM accounts
            WHERE id = ? AND current_balance = 0
            """, accountId))
            .containsEntry("is_active", false)
            .containsEntry("deleted_date", null);

        assertThat(jdbcTemplate.queryForObject(openingJournalSql, Long.class, accountId))
            .isEqualTo(originalJournalEntryId);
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

    private void insertOtherUsersWorkspace(String name) {
        jdbcTemplate.update("""
            INSERT INTO workspaces (
                workspace_type_id, name, created_by_user_id, is_active
            )
            SELECT t.id, ?, u.id, TRUE
            FROM workspace_types t
            JOIN users u ON u.email = 'other@example.com'
            WHERE t.code = 'GROUP'
            """, name);

        jdbcTemplate.update("""
            INSERT INTO workspace_members (
                workspace_id, user_id, workspace_member_role_id, is_active
            )
            SELECT w.id, w.created_by_user_id, r.id, TRUE
            FROM workspaces w
            JOIN workspace_member_roles r ON r.code = 'OWNER'
            WHERE w.name = ?
            """, name);
    }

    private SharedWorkspaceFixture createSharedWorkspaceFixture() {
        jdbcTemplate.update("""
            INSERT INTO users (
                language_id, user_account_status_id, user_number,
                name, nickname, email, password, birthday, phone,
                email_verified, sms_verified, is_active, created_date, updated_date
            )
            SELECT language_id, user_account_status_id, 'TESTUSER02',
                'Other User', 'Other', 'other@example.com', password,
                birthday, '0987654321',
                TRUE, TRUE, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM users
            WHERE email = 'test@example.com'
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_types (code, name, is_active)
            VALUES ('GROUP', '群組工作區', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_member_roles (code, name, is_active)
            VALUES ('VIEWER', '工作區檢視者', TRUE)
            """);

        insertOtherUsersWorkspace("共享工作區");
        insertOtherUsersWorkspace("未加入的工作區");

        jdbcTemplate.update("""
            INSERT INTO workspace_members (
                workspace_id, user_id, workspace_member_role_id, is_active
            )
            SELECT w.id, u.id, r.id, TRUE
            FROM workspaces w
            JOIN users u ON u.email = 'test@example.com'
            JOIN workspace_member_roles r ON r.code = 'VIEWER'
            WHERE w.name = '共享工作區'
            """);

        Long joinedWorkspaceId = jdbcTemplate.queryForObject("""
            SELECT id FROM workspaces WHERE name = ?
            """, Long.class, "共享工作區");

        Long otherWorkspaceId = jdbcTemplate.queryForObject("""
            SELECT id FROM workspaces WHERE name = ?
            """, Long.class, "未加入的工作區");

        return new SharedWorkspaceFixture(joinedWorkspaceId, otherWorkspaceId);
    }

    private void insertLedgerPermission(String code, String name) {
        int inserted = jdbcTemplate.update("""
            INSERT INTO workspace_permissions (
                workspace_permission_type_id, code, name, is_active
            )
            SELECT id, ?, ?, TRUE
            FROM workspace_permission_types
            WHERE code = 'LEDGER'
            """, code, name);

        assertThat(inserted).isEqualTo(1);
    }

    private void grantWorkspacePermission(String roleCode, String permissionCode) {
        int inserted = jdbcTemplate.update("""
            INSERT INTO workspace_member_role_permissions (
                workspace_member_role_id, workspace_permission_id, is_active
            )
            SELECT r.id, p.id, TRUE
            FROM workspace_member_roles r
            CROSS JOIN workspace_permissions p
            WHERE r.code = ? AND p.code = ?
            """, roleCode, permissionCode);

        assertThat(inserted).isEqualTo(1);
    }

    private LedgerReferenceFixture createLedgerReferenceFixture() {
        jdbcTemplate.update("""
            INSERT INTO ledger_types (
                code, name, is_active, created_date, updated_date
            )
            VALUES ('CASHFLOW', '收支帳', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        jdbcTemplate.update("""
            INSERT INTO currencies (
                code, name, is_fiat, is_crypto, created_date, updated_date
            )
            VALUES ('TWD', '新台幣', TRUE, FALSE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
            """);

        Long ledgerTypeId = jdbcTemplate.queryForObject(
            "SELECT id FROM ledger_types WHERE code = 'CASHFLOW'", Long.class
        );
        Long currencyId = jdbcTemplate.queryForObject(
            "SELECT id FROM currencies WHERE code = 'TWD'", Long.class
        );

        return new LedgerReferenceFixture(ledgerTypeId, currencyId);
    }

    private long insertChartOfAccount(
        long workspaceId,
        String accountClassCode,
        String code,
        String name
    ) {
        jdbcTemplate.update("""
            INSERT INTO chart_of_accounts (
                workspace_id, account_class_id, code, name, is_active
            )
            SELECT ?, ac.id, ?, ?, TRUE
            FROM account_classes ac
            WHERE ac.code = ?
            AND NOT EXISTS (
                SELECT 1
                FROM chart_of_accounts coa
                WHERE coa.workspace_id = ?
                    AND coa.code = ?
            )
            """, workspaceId, code, name, accountClassCode,
            workspaceId, code);

        Long chartOfAccountId = jdbcTemplate.queryForObject("""
            SELECT coa.id
            FROM chart_of_accounts coa
            JOIN account_classes ac
                ON ac.id = coa.account_class_id
            WHERE coa.workspace_id = ?
            AND coa.code = ?
            AND ac.code = ?
            AND coa.is_active = TRUE
            AND coa.deleted_date IS NULL
            """, Long.class, workspaceId, code, accountClassCode);

        return java.util.Objects.requireNonNull(chartOfAccountId);
    }

    private record LedgerReferenceFixture(Long ledgerTypeId, Long currencyId) {}

    private record SharedWorkspaceFixture(
        Long joinedWorkspaceId,
        Long otherWorkspaceId
    ) {}
}
