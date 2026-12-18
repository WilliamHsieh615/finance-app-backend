package com.williamhsieh.financeapp.finance.ledger;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;
import com.williamhsieh.financeapp.support.IntegrationTestSupport;

class LedgerTypeIntegrationTest
    extends IntegrationTestSupport {

    @BeforeEach
    void setUpLedgerTypes() {
        jdbcTemplate.update(
            "DELETE FROM ledger_types"
        );

        jdbcTemplate.update(
            """
            INSERT INTO ledger_types (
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
                    'CASHFLOW',
                    '收支帳',
                    '記錄日常收入與支出',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    2,
                    'INVESTMENT',
                    '投資帳',
                    '記錄股票、基金及其他投資',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    3,
                    'INACTIVE_TYPE',
                    '停用帳本',
                    '這筆資料不應回傳',
                    FALSE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                ),
                (
                    4,
                    'DELETED_TYPE',
                    '已刪除帳本',
                    '這筆資料不應回傳',
                    TRUE,
                    CURRENT_TIMESTAMP,
                    CURRENT_TIMESTAMP
                )
            """
        );

        jdbcTemplate.update(
            """
            UPDATE ledger_types
            SET deleted_date = CURRENT_TIMESTAMP
            WHERE id = 4
            """
        );
    }

    @Test
    void unauthenticatedUserCannotGetLedgerTypes()
        throws Exception {

        mockMvc.perform(
                get("/api/v1/ledger-types")
                    .accept(
                        MediaType.APPLICATION_JSON
                    )
            )
            .andExpect(
                status().isUnauthorized()
            )
            .andExpect(
                content().contentTypeCompatibleWith(
                    MediaType.APPLICATION_JSON
                )
            )
            .andExpect(
                jsonPath("$.status")
                    .value(401)
            )
            .andExpect(
                jsonPath("$.code")
                    .value("UNAUTHORIZED")
            );
    }

    @Test
    void authenticatedUserCanGetActiveLedgerTypes()
        throws Exception {

        String accessToken =
            loginAsDefaultUser();

        mockMvc.perform(
                get("/api/v1/ledger-types")
                    .header(
                        HttpHeaders.AUTHORIZATION,
                        "Bearer " + accessToken
                    )
                    .accept(
                        MediaType.APPLICATION_JSON
                    )
            )
            .andExpect(status().isOk())
            .andExpect(
                content().contentTypeCompatibleWith(
                    MediaType.APPLICATION_JSON
                )
            )
            .andExpect(
                jsonPath("$.length()")
                    .value(2)
            )
            .andExpect(
                jsonPath("$[0].id")
                    .value(1)
            )
            .andExpect(
                jsonPath("$[0].code")
                    .value("CASHFLOW")
            )
            .andExpect(
                jsonPath("$[0].name")
                    .value("收支帳")
            )
            .andExpect(
                jsonPath("$[0].note")
                    .value("記錄日常收入與支出")
            )
            .andExpect(
                jsonPath("$[1].id")
                    .value(2)
            )
            .andExpect(
                jsonPath("$[1].code")
                    .value("INVESTMENT")
            )
            .andExpect(
                jsonPath(
                    "$[?(@.code == 'INACTIVE_TYPE')]"
                ).isEmpty()
            )
            .andExpect(
                jsonPath(
                    "$[?(@.code == 'DELETED_TYPE')]"
                ).isEmpty()
            );
    }

    private String loginAsDefaultUser()
        throws Exception {

        String requestBody = """
            {
              "email": "test@example.com",
              "password": "Password123!"
            }
            """;

        MvcResult loginResult =
            mockMvc.perform(
                    post("/api/v1/auth/login")
                        .contentType(
                            MediaType.APPLICATION_JSON
                        )
                        .accept(
                            MediaType.APPLICATION_JSON
                        )
                        .content(requestBody)
                )
                .andExpect(status().isOk())
                .andReturn();

        return JsonPath.read(
            loginResult
                .getResponse()
                .getContentAsString(),
            "$.accessToken"
        );
    }
}
