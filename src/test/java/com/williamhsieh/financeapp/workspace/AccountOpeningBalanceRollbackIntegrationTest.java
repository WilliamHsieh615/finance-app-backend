package com.williamhsieh.financeapp.workspace;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;

import java.util.List;
import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.EntityManager;

import com.jayway.jsonpath.JsonPath;

import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;

import com.williamhsieh.financeapp.finance.account.service.AccountOpeningBalanceService;
import com.williamhsieh.financeapp.support.IntegrationTestSupport;
import com.williamhsieh.financeapp.finance.account.dto.request.PostAccountOpeningBalanceRequest;
import com.williamhsieh.financeapp.finance.account.entity.AccountOpeningBalance;
import com.williamhsieh.financeapp.finance.account.repository.AccountOpeningBalanceRepository;

@TestPropertySource(properties = """
    spring.datasource.url=jdbc:h2:mem:opening_balance_rollback;MODE=MySQL;DATABASE_TO_LOWER=TRUE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;DB_CLOSE_DELAY=-1
    """)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class AccountOpeningBalanceRollbackIntegrationTest extends IntegrationTestSupport {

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
            INSERT INTO workspace_types (code, name, is_active)
            VALUES ('PERSONAL', '個人工作區', TRUE)
            """);

        jdbcTemplate.update("""
            INSERT INTO workspace_member_roles (code, name, is_active)
            VALUES ('OWNER', '工作區擁有者', TRUE)
            """);

        insertAccountClassDefinitions();

        insertChartOfAccountTemplateDefinitions();
    }

    @Autowired
    private AccountOpeningBalanceService accountOpeningBalanceService;

    @Autowired
    private EntityManager entityManager;

    @MockitoSpyBean
    private AccountOpeningBalanceRepository accountOpeningBalanceRepository;

    @Test
    void rollsBackOpeningBalanceWhenRegistrationFails() throws Exception {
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

        int insertedAccountCount = jdbcTemplate.update("""
            INSERT INTO accounts (
                ledger_id, account_type_id, chart_of_account_id, currency_id, name,
                current_balance, is_active, created_date, updated_date
            )
            SELECT ?, at.id, coa.id, ?, '期初測試現金',
                0, TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM account_types at
            JOIN chart_of_accounts coa
                ON coa.workspace_id = ?
            AND coa.account_class_id = at.account_class_id
            AND coa.code = 'CASH_ON_HAND'
            WHERE at.ledger_type_id = ?
            AND at.code = 'CASH'
            """, ledgerId, currencyId, workspaceId.longValue(),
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

        doAnswer(invocation -> {
            // 此時 Service 已準備好傳票、分錄和兩邊餘額，
            // 先送出 SQL，但不提交，再模擬最後一步失敗。
            entityManager.flush();
            throw new IllegalStateException("模擬期初登記失敗");
        }).when(accountOpeningBalanceRepository).save(any(AccountOpeningBalance.class));

        assertThatThrownBy(() ->
            accountOpeningBalanceService.postOpeningBalance(
                userId, workspaceId.longValue(), ledgerId, accountId,
                new PostAccountOpeningBalanceRequest(
                    new BigDecimal("1000"), LocalDate.of(2026, 12, 1)
                )
            )
        ).isInstanceOf(IllegalStateException.class)
            .hasMessage("模擬期初登記失敗");

        // 呼叫已結束，下面的 JDBC 查詢不在原本那筆入帳交易裡。
        for (String sql : List.of(
            "SELECT COUNT(*) FROM journal_entries",
            "SELECT COUNT(*) FROM transaction_entries",
            "SELECT COUNT(*) FROM account_opening_balances"
        )) {
            assertThat(jdbcTemplate.queryForObject(sql, Long.class)).isZero();
        }

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM accounts
            WHERE ledger_id = ?
            """, Long.class, ledgerId)).isEqualTo(1L);

        assertThat(jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM accounts
            WHERE id = ? AND current_balance = 0
            """, Long.class, accountId)).isEqualTo(1L);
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

    private record LedgerReferenceFixture(Long ledgerTypeId, Long currencyId) {}

    private void insertAccountClassDefinitions() {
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
}
