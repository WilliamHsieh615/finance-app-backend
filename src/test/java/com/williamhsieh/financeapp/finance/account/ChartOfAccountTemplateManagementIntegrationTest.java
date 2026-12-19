package com.williamhsieh.financeapp.finance.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import com.williamhsieh.financeapp.support.IntegrationTestSupport;

@Transactional
class ChartOfAccountTemplateManagementIntegrationTest
    extends IntegrationTestSupport {

    private static final String PATH =
        "/api/v1/admin/chart-of-account-templates";

    @BeforeEach
    void insertChartOfAccountTemplateManagementDefinitions() {

        insertAccountClassDefinitions();
        insertChartOfAccountTemplateDefinitions();
        insertChartOfAccountTemplateChangeTypeDefinitions();
        insertChartOfAccountTemplateManagementPermissions();
    }

    @Test
    void rejectsChartOfAccountTemplateListWithoutAccessToken()
        throws Exception {

        mockMvc.perform(
                get(PATH)
            )
            .andExpect(status().isUnauthorized());
    }

    @Test
    void returnsChartOfAccountTemplatesForAuthorizedAdmin()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                get(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").isNumber())
            .andExpect(jsonPath("$[0].code").value("BASIC"))
            .andExpect(jsonPath("$[0].name").value("基礎會計科目範本"))
            .andExpect(jsonPath("$[0].note").value("工作區共用的基礎會計科目"))
            .andExpect(jsonPath("$[0].active").value(true));
    }

    @Test
    void rejectsChartOfAccountTemplateListWithoutReadPermission()
        throws Exception {

        String authorization = "Bearer " + loginAsDefaultUser();

        mockMvc.perform(
                get(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden());
    }

    @Test
    void returnsNonDeletedChartOfAccountTemplatesOrderedByCode()
        throws Exception {

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_templates (
                code, name, is_active, deleted_date
            )
            VALUES
                ('PERSONAL', '個人會計科目範本', FALSE, NULL),
                ('FAMILY', '家庭會計科目範本', TRUE, NULL),
                ('COMPANY', '公司會計科目範本', FALSE, CURRENT_TIMESTAMP)
            """);

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                get(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(3))

            .andExpect(jsonPath("$[0].code").value("BASIC"))
            .andExpect(jsonPath("$[0].active").value(true))

            .andExpect(jsonPath("$[1].code").value("FAMILY"))
            .andExpect(jsonPath("$[1].active").value(true))

            .andExpect(jsonPath("$[2].code").value("PERSONAL"))
            .andExpect(jsonPath("$[2].active").value(false));
    }

    @Test
    void returnsChartOfAccountTemplateForAuthorizedAdmin()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                get(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(templateId))
            .andExpect(jsonPath("$.code").value("BASIC"))
            .andExpect(jsonPath("$.name").value("基礎會計科目範本"))
            .andExpect(jsonPath("$.note").value("工作區共用的基礎會計科目"))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.createdDate").exists())
            .andExpect(jsonPath("$.updatedDate").exists());
    }

    @Test
    void returnsInactiveChartOfAccountTemplateForAuthorizedAdmin()
        throws Exception {

        jdbcTemplate.update("""
            UPDATE chart_of_account_templates
            SET is_active = FALSE
            WHERE code = 'BASIC'
            """);

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                get(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(templateId))
            .andExpect(jsonPath("$.code").value("BASIC"))
            .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void rejectsChartOfAccountTemplateNotFound()
        throws Exception {

        Long templateId = 999999L;

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                get(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND"))
            .andExpect(jsonPath("$.message")
                .value("找不到指定的會計科目範本"));
    }

    @Test
    void rejectsDeletedChartOfAccountTemplate()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        jdbcTemplate.update("""
            UPDATE chart_of_account_templates
            SET is_active = FALSE,
                deleted_date = CURRENT_TIMESTAMP
            WHERE id = ?
            """,
            templateId
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                get(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND"))
            .andExpect(jsonPath("$.message")
                .value("找不到指定的會計科目範本"));
    }

    @Test
    void rejectsChartOfAccountTemplateWithoutAccessToken()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        mockMvc.perform(
                get(PATH + "/{templateId}", templateId)
            )
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsChartOfAccountTemplateWithoutReadPermission()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        String authorization = "Bearer " + loginAsDefaultUser();

        mockMvc.perform(
                get(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden());
    }

    @Test
    void createsChartOfAccountTemplateForAuthorizedAdmin()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "COMPANY",
                "name": "公司會計科目範本",
                "note": "適用於公司及企業組織的會計科目範本"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").isNumber())
            .andExpect(jsonPath("$.code").value("COMPANY"))
            .andExpect(jsonPath("$.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$.note")
                .value("適用於公司及企業組織的會計科目範本"))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.createdDate").exists())
            .andExpect(jsonPath("$.updatedDate").exists());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
                AND name = '公司會計科目範本'
                AND note = '適用於公司及企業組織的會計科目範本'
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void createsChartOfAccountTemplateWithNormalizedValues()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "company",
                "name": "  公司會計科目範本  ",
                "note": "  適用於公司及企業組織  "
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.code").value("COMPANY"))
            .andExpect(jsonPath("$.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$.note").value("適用於公司及企業組織"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
                AND name = '公司會計科目範本'
                AND note = '適用於公司及企業組織'
            """,
            Long.class
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void createsChartOfAccountTemplateWithBlankNoteAsNull()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "COMPANY",
                "name": "公司會計科目範本",
                "note": "   "
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.code").value("COMPANY"))
            .andExpect(jsonPath("$.note").value(nullValue()));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
                AND note IS NULL
            """,
            Long.class
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void rejectsDuplicateChartOfAccountTemplateCode()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "BASIC",
                "name": "重複的會計科目範本",
                "note": "測試範本代碼重複"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_CODE_ALREADY_EXISTS"))
            .andExpect(jsonPath("$.message")
                .value("已存在相同代碼的會計科目範本"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void rejectsDuplicateChartOfAccountTemplateCodeIgnoringCase()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "basic",
                "name": "重複的會計科目範本"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_CODE_ALREADY_EXISTS"))
            .andExpect(jsonPath("$.message")
                .value("已存在相同代碼的會計科目範本"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE UPPER(code) = 'BASIC'
            """,
            Long.class
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void rejectsDuplicateDeletedChartOfAccountTemplateCode()
        throws Exception {

        jdbcTemplate.update("""
            UPDATE chart_of_account_templates
            SET is_active = FALSE,
                deleted_date = CURRENT_TIMESTAMP
            WHERE code = 'BASIC'
            """);

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "BASIC",
                "name": "新的基礎會計科目範本"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_CODE_ALREADY_EXISTS"))
            .andExpect(jsonPath("$.message")
                .value("已存在相同代碼的會計科目範本"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void rejectsChartOfAccountTemplateCreationWithBlankCode()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "",
                "name": "公司會計科目範本"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE name = '公司會計科目範本'
            """,
            Long.class
        );

        assertThat(count).isZero();
    }

    @Test
    void rejectsChartOfAccountTemplateCreationWithInvalidCode()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "COMPANY-TEMPLATE",
                "name": "公司會計科目範本"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'COMPANY-TEMPLATE'
            """,
            Long.class
        );

        assertThat(count).isZero();
    }

    @Test
    void rejectsChartOfAccountTemplateCreationWithCodeTooLong()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "%s",
                "name": "公司會計科目範本"
            }
            """.formatted("A".repeat(51));

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE name = '公司會計科目範本'
            """,
            Long.class
        );

        assertThat(count).isZero();
    }

    @Test
    void rejectsChartOfAccountTemplateCreationWithBlankName()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "COMPANY",
                "name": "   "
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assertThat(count).isZero();
    }

    @Test
    void rejectsChartOfAccountTemplateCreationWithNameTooLong()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "COMPANY",
                "name": "%s"
            }
            """.formatted("A".repeat(101));

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assertThat(count).isZero();
    }

    @Test
    void rejectsChartOfAccountTemplateCreationWithNoteTooLong()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "COMPANY",
                "name": "公司會計科目範本",
                "note": "%s"
            }
            """.formatted("A".repeat(256));

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assertThat(count).isZero();
    }

    @Test
    void rejectsChartOfAccountTemplateCreationWithoutAccessToken()
        throws Exception {

        String requestBody = """
            {
                "code": "COMPANY",
                "name": "公司會計科目範本"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isUnauthorized());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assertThat(count).isZero();
    }

    @Test
    void rejectsChartOfAccountTemplateCreationWithoutCreatePermission()
        throws Exception {

        String authorization = "Bearer " + loginAsDefaultUser();

        String requestBody = """
            {
                "code": "COMPANY",
                "name": "公司會計科目範本"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isForbidden());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assertThat(count).isZero();
    }

    @Test
    void recordsChartOfAccountTemplateCreatedChangeLog()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "COMPANY",
                "name": "公司會計科目範本",
                "note": "適用於公司及企業組織"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isCreated());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs cl
            JOIN chart_of_account_templates t
                ON t.id = cl.chart_of_account_template_id
            JOIN chart_of_account_template_change_types ct
                ON ct.id = cl.chart_of_account_template_change_type_id
            WHERE t.code = 'COMPANY'
                AND ct.code = 'CREATED'
                AND cl.changed_by_user_id = 100
                AND cl.previous_code IS NULL
                AND cl.previous_name IS NULL
                AND cl.previous_note IS NULL
                AND cl.previous_is_active IS NULL
                AND cl.previous_deleted_date IS NULL
                AND cl.new_code = 'COMPANY'
                AND cl.new_name = '公司會計科目範本'
                AND cl.new_note = '適用於公司及企業組織'
                AND cl.new_is_active = TRUE
                AND cl.new_deleted_date IS NULL
                AND cl.changed_date IS NOT NULL
            """,
            Long.class
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void doesNotRecordChangeLogWhenChartOfAccountTemplateCreationFails()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "BASIC",
                "name": "重複的會計科目範本"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_CODE_ALREADY_EXISTS"));

        Long templateCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assertThat(templateCount).isEqualTo(1L);

        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs
            """,
            Long.class
        );

        assertThat(changeLogCount).isZero();
    }

    @Test
    void updatesChartOfAccountTemplateForAuthorizedAdmin()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "新版基礎會計科目範本",
                "note": "更新後的會計科目範本說明"
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(templateId))
            .andExpect(jsonPath("$.code").value("BASIC"))
            .andExpect(jsonPath("$.name").value("新版基礎會計科目範本"))
            .andExpect(jsonPath("$.note").value("更新後的會計科目範本說明"))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.createdDate").exists())
            .andExpect(jsonPath("$.updatedDate").exists());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND code = 'BASIC'
                AND name = '新版基礎會計科目範本'
                AND note = '更新後的會計科目範本說明'
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void recordsChartOfAccountTemplateUpdatedChangeLog()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "新版基礎會計科目範本",
                "note": "更新後的會計科目範本說明"
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs cl
            JOIN chart_of_account_template_change_types ct
                ON ct.id = cl.chart_of_account_template_change_type_id
            WHERE cl.chart_of_account_template_id = ?
                AND ct.code = 'UPDATED'
                AND cl.changed_by_user_id = 100
                AND cl.previous_code = 'BASIC'
                AND cl.new_code = 'BASIC'
                AND cl.previous_name = '基礎會計科目範本'
                AND cl.new_name = '新版基礎會計科目範本'
                AND cl.previous_note = '工作區共用的基礎會計科目'
                AND cl.new_note = '更新後的會計科目範本說明'
                AND cl.previous_is_active = TRUE
                AND cl.new_is_active = TRUE
                AND cl.previous_deleted_date IS NULL
                AND cl.new_deleted_date IS NULL
                AND cl.changed_date IS NOT NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void doesNotRecordChangeLogWhenChartOfAccountTemplateIsUnchanged()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "基礎會計科目範本",
                "note": "工作區共用的基礎會計科目"
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(templateId))
            .andExpect(jsonPath("$.name").value("基礎會計科目範本"))
            .andExpect(jsonPath("$.note").value("工作區共用的基礎會計科目"));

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
    void updatesChartOfAccountTemplateWithNormalizedValues()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "  新版基礎會計科目範本  ",
                "note": "  更新後的會計科目範本說明  "
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("新版基礎會計科目範本"))
            .andExpect(jsonPath("$.note").value("更新後的會計科目範本說明"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND name = '新版基礎會計科目範本'
                AND note = '更新後的會計科目範本說明'
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void updatesChartOfAccountTemplateWithBlankNoteAsNull()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "基礎會計科目範本",
                "note": "   "
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.note").value(nullValue()));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND note IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs cl
            JOIN chart_of_account_template_change_types ct
                ON ct.id = cl.chart_of_account_template_change_type_id
            WHERE cl.chart_of_account_template_id = ?
                AND ct.code = 'UPDATED'
                AND cl.previous_note = '工作區共用的基礎會計科目'
                AND cl.new_note IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(changeLogCount).isEqualTo(1L);
    }

    @Test
    void updatesInactiveChartOfAccountTemplateForAuthorizedAdmin()
        throws Exception {

        jdbcTemplate.update("""
            UPDATE chart_of_account_templates
            SET is_active = FALSE
            WHERE code = 'BASIC'
            """);

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "新版基礎會計科目範本",
                "note": "更新停用中的範本資料"
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("新版基礎會計科目範本"))
            .andExpect(jsonPath("$.active").value(false));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND name = '新版基礎會計科目範本'
                AND note = '更新停用中的範本資料'
                AND is_active = FALSE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs cl
            JOIN chart_of_account_template_change_types ct
                ON ct.id = cl.chart_of_account_template_change_type_id
            WHERE cl.chart_of_account_template_id = ?
                AND ct.code = 'UPDATED'
                AND cl.previous_is_active = FALSE
                AND cl.new_is_active = FALSE
            """,
            Long.class,
            templateId
        );

        assertThat(changeLogCount).isEqualTo(1L);
    }

    @Test
    void rejectsChartOfAccountTemplateUpdateNotFound()
        throws Exception {

        Long templateId = 999999L;

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "不存在的會計科目範本",
                "note": "測試修改不存在的範本"
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND"))
            .andExpect(jsonPath("$.message")
                .value("找不到指定的會計科目範本"));

        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs
            """,
            Long.class
        );

        assertThat(changeLogCount).isZero();
    }

    @Test
    void rejectsDeletedChartOfAccountTemplateUpdate()
        throws Exception {

        jdbcTemplate.update("""
            UPDATE chart_of_account_templates
            SET is_active = FALSE,
                deleted_date = CURRENT_TIMESTAMP
            WHERE code = 'BASIC'
            """);

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "不應被修改的會計科目範本",
                "note": "測試修改已軟刪除的範本"
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND"))
            .andExpect(jsonPath("$.message")
                .value("找不到指定的會計科目範本"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND code = 'BASIC'
                AND name = '基礎會計科目範本'
                AND note = '工作區共用的基礎會計科目'
                AND is_active = FALSE
                AND deleted_date IS NOT NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateUpdateWithBlankName()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "   ",
                "note": "測試空白名稱"
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND name = '基礎會計科目範本'
                AND note = '工作區共用的基礎會計科目'
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateUpdateWithNameTooLong()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "%s",
                "note": "測試名稱長度限制"
            }
            """.formatted("A".repeat(101));

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND name = '基礎會計科目範本'
                AND note = '工作區共用的基礎會計科目'
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateUpdateWithNoteTooLong()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "新版基礎會計科目範本",
                "note": "%s"
            }
            """.formatted("A".repeat(256));

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND name = '基礎會計科目範本'
                AND note = '工作區共用的基礎會計科目'
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateUpdateWithoutAccessToken()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        String requestBody = """
            {
                "name": "不應被修改的會計科目範本",
                "note": "測試未登入修改範本"
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isUnauthorized());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND name = '基礎會計科目範本'
                AND note = '工作區共用的基礎會計科目'
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateUpdateWithoutUpdatePermission()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        String authorization = "Bearer " + loginAsDefaultUser();

        String requestBody = """
            {
                "name": "不應被修改的會計科目範本",
                "note": "測試沒有修改權限"
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isForbidden());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND name = '基礎會計科目範本'
                AND note = '工作區共用的基礎會計科目'
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void deactivatesChartOfAccountTemplateForAuthorizedAdmin()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": false
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(templateId))
            .andExpect(jsonPath("$.code").value("COMPANY"))
            .andExpect(jsonPath("$.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$.note").value("適用於公司及企業組織"))
            .andExpect(jsonPath("$.active").value(false))
            .andExpect(jsonPath("$.updatedDate").exists());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND code = 'COMPANY'
                AND name = '公司會計科目範本'
                AND note = '適用於公司及企業組織'
                AND is_active = FALSE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void recordsChartOfAccountTemplateDeactivatedChangeLog()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": false
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs cl
            JOIN chart_of_account_template_change_types ct
                ON ct.id = cl.chart_of_account_template_change_type_id
            WHERE cl.chart_of_account_template_id = ?
                AND ct.code = 'DEACTIVATED'
                AND cl.changed_by_user_id = 100
                AND cl.previous_code = 'COMPANY'
                AND cl.new_code = 'COMPANY'
                AND cl.previous_name = '公司會計科目範本'
                AND cl.new_name = '公司會計科目範本'
                AND cl.previous_note = '適用於公司及企業組織'
                AND cl.new_note = '適用於公司及企業組織'
                AND cl.previous_is_active = TRUE
                AND cl.new_is_active = FALSE
                AND cl.previous_deleted_date IS NULL
                AND cl.new_deleted_date IS NULL
                AND cl.changed_date IS NOT NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void reactivatesChartOfAccountTemplateForAuthorizedAdmin()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": true
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(templateId))
            .andExpect(jsonPath("$.code").value("COMPANY"))
            .andExpect(jsonPath("$.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$.note").value("適用於公司及企業組織"))
            .andExpect(jsonPath("$.active").value(true))
            .andExpect(jsonPath("$.updatedDate").exists());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND code = 'COMPANY'
                AND name = '公司會計科目範本'
                AND note = '適用於公司及企業組織'
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void recordsChartOfAccountTemplateReactivatedChangeLog()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": true
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs cl
            JOIN chart_of_account_template_change_types ct
                ON ct.id = cl.chart_of_account_template_change_type_id
            WHERE cl.chart_of_account_template_id = ?
                AND ct.code = 'REACTIVATED'
                AND cl.changed_by_user_id = 100
                AND cl.previous_code = 'COMPANY'
                AND cl.new_code = 'COMPANY'
                AND cl.previous_name = '公司會計科目範本'
                AND cl.new_name = '公司會計科目範本'
                AND cl.previous_note = '適用於公司及企業組織'
                AND cl.new_note = '適用於公司及企業組織'
                AND cl.previous_is_active = FALSE
                AND cl.new_is_active = TRUE
                AND cl.previous_deleted_date IS NULL
                AND cl.new_deleted_date IS NULL
                AND cl.changed_date IS NOT NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void rejectsDefaultChartOfAccountTemplateDeactivation()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": false
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("DEFAULT_CHART_OF_ACCOUNT_TEMPLATE_CANNOT_BE_DEACTIVATED"))
            .andExpect(jsonPath("$.message")
                .value("預設會計科目範本不可停用"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND code = 'BASIC'
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void doesNotRecordChangeLogWhenChartOfAccountTemplateIsAlreadyActive()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": true
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(templateId))
            .andExpect(jsonPath("$.active").value(true));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void doesNotRecordChangeLogWhenChartOfAccountTemplateIsAlreadyInactive()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": false
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(templateId))
            .andExpect(jsonPath("$.active").value(false));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = FALSE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateStatusUpdateNotFound()
        throws Exception {

        Long templateId = 999999L;

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": false
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND"))
            .andExpect(jsonPath("$.message")
                .value("找不到指定的會計科目範本"));

        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs
            """,
            Long.class
        );

        assertThat(changeLogCount).isZero();
    }

    @Test
    void rejectsDeletedChartOfAccountTemplateStatusUpdate()
        throws Exception {

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_templates (
                code, name, note,
                is_active, deleted_date
            )
            VALUES (
                'COMPANY',
                '公司會計科目範本',
                '適用於公司及企業組織',
                FALSE,
                CURRENT_TIMESTAMP
            )
            """);

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": true
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND"))
            .andExpect(jsonPath("$.message")
                .value("找不到指定的會計科目範本"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = FALSE
                AND deleted_date IS NOT NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateStatusUpdateWithoutActive()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {}
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateStatusUpdateWithNullActive()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": null
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isBadRequest());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateStatusUpdateWithoutAccessToken()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        String requestBody = """
            {
                "active": false
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isUnauthorized());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateStatusUpdateWithoutStatusUpdatePermission()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        String authorization = "Bearer " + loginAsDefaultUser();

        String requestBody = """
            {
                "active": false
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isForbidden());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void softDeletesChartOfAccountTemplateForAuthorizedAdmin()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_DELETE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND code = 'COMPANY'
                AND name = '公司會計科目範本'
                AND note = '適用於公司及企業組織'
                AND is_active = FALSE
                AND deleted_date IS NOT NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void recordsChartOfAccountTemplateDeletedChangeLog()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_DELETE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs cl
            JOIN chart_of_account_template_change_types ct
                ON ct.id = cl.chart_of_account_template_change_type_id
            JOIN chart_of_account_templates t
                ON t.id = cl.chart_of_account_template_id
            WHERE cl.chart_of_account_template_id = ?
                AND ct.code = 'DELETED'
                AND cl.changed_by_user_id = 100
                AND cl.previous_code = 'COMPANY'
                AND cl.new_code = 'COMPANY'
                AND cl.previous_name = '公司會計科目範本'
                AND cl.new_name = '公司會計科目範本'
                AND cl.previous_note = '適用於公司及企業組織'
                AND cl.new_note = '適用於公司及企業組織'
                AND cl.previous_is_active = FALSE
                AND cl.new_is_active = FALSE
                AND cl.previous_deleted_date IS NULL
                AND cl.new_deleted_date IS NOT NULL
                AND cl.new_deleted_date = t.deleted_date
                AND cl.changed_date IS NOT NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);
    }

    @Test
    void rejectsDefaultChartOfAccountTemplateDeletion()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_DELETE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("DEFAULT_CHART_OF_ACCOUNT_TEMPLATE_CANNOT_BE_DELETED"))
            .andExpect(jsonPath("$.message")
                .value("預設會計科目範本不可刪除"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND code = 'BASIC'
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsActiveChartOfAccountTemplateDeletion()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_DELETE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_STILL_ACTIVE"))
            .andExpect(jsonPath("$.message")
                .value("請先停用會計科目範本再進行刪除"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateDeletionWithActiveItems()
        throws Exception {

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_templates (
                code, name, is_active
            )
            VALUES (
                'COMPANY',
                '公司會計科目範本',
                FALSE
            )
            """);

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_template_items (
                chart_of_account_template_id,
                account_class_id,
                code, name, is_system, is_active
            )
            SELECT ?, id,
                'OFFICE_EXPENSE',
                '辦公費用',
                FALSE,
                TRUE
            FROM account_classes
            WHERE code = 'EXPENSE'
            """,
            templateId
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_DELETE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_HAS_ITEMS"))
            .andExpect(jsonPath("$.message")
                .value("此會計科目範本仍包含未刪除的科目明細"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = FALSE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

        Long itemCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_items
            WHERE chart_of_account_template_id = ?
                AND code = 'OFFICE_EXPENSE'
                AND is_active = TRUE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(itemCount).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateDeletionWithInactiveItems()
        throws Exception {

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_templates (
                code, name, is_active
            )
            VALUES (
                'COMPANY',
                '公司會計科目範本',
                FALSE
            )
            """);

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_template_items (
                chart_of_account_template_id,
                account_class_id,
                code, name, is_system, is_active
            )
            SELECT ?, id,
                'OFFICE_EXPENSE',
                '辦公費用',
                FALSE,
                FALSE
            FROM account_classes
            WHERE code = 'EXPENSE'
            """,
            templateId
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_DELETE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_HAS_ITEMS"))
            .andExpect(jsonPath("$.message")
                .value("此會計科目範本仍包含未刪除的科目明細"));

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = FALSE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

        Long itemCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_items
            WHERE chart_of_account_template_id = ?
                AND code = 'OFFICE_EXPENSE'
                AND is_active = FALSE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(itemCount).isEqualTo(1L);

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
    void softDeletesChartOfAccountTemplateWithOnlyDeletedItems()
        throws Exception {

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_templates (
                code, name, is_active
            )
            VALUES (
                'COMPANY',
                '公司會計科目範本',
                FALSE
            )
            """);

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_template_items (
                chart_of_account_template_id,
                account_class_id,
                code, name, is_system,
                is_active, deleted_date
            )
            SELECT ?, id,
                'OFFICE_EXPENSE',
                '辦公費用',
                FALSE,
                FALSE,
                CURRENT_TIMESTAMP
            FROM account_classes
            WHERE code = 'EXPENSE'
            """,
            templateId
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_DELETE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = FALSE
                AND deleted_date IS NOT NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

        Long itemCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_items
            WHERE chart_of_account_template_id = ?
                AND code = 'OFFICE_EXPENSE'
                AND is_active = FALSE
                AND deleted_date IS NOT NULL
            """,
            Long.class,
            templateId
        );

        assertThat(itemCount).isEqualTo(1L);
    }

    @Test
    void rejectsChartOfAccountTemplateDeletionNotFound()
        throws Exception {

        Long templateId = 999999L;

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_DELETE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND"))
            .andExpect(jsonPath("$.message")
                .value("找不到指定的會計科目範本"));

        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs
            """,
            Long.class
        );

        assertThat(changeLogCount).isZero();
    }

    @Test
    void rejectsDeletedChartOfAccountTemplateDeletion()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_DELETE"
        );

        String authorization = "Bearer " + loginAsAdmin();

        // 第一次刪除，應成功。
        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        var deletedChartOfAccountTemplate = jdbcTemplate.queryForMap("""
            SELECT code, name, note,
                is_active, updated_date, deleted_date
            FROM chart_of_account_templates
            WHERE id = ?
            """,
            templateId
        );

        // 第二次刪除，應拒絕。
        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND"))
            .andExpect(jsonPath("$.message")
                .value("找不到指定的會計科目範本"));

        // 確認第二次刪除沒有修改任何資料。
        assertThat(jdbcTemplate.queryForMap("""
            SELECT code, name, note,
                is_active, updated_date, deleted_date
            FROM chart_of_account_templates
            WHERE id = ?
            """,
            templateId
        )).isEqualTo(deletedChartOfAccountTemplate);

        Long changeLogCount = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_template_change_logs
            WHERE chart_of_account_template_id = ?
            """,
            Long.class,
            templateId
        );

        assertThat(changeLogCount).isEqualTo(1L);
    }

    @Test
    void rejectsChartOfAccountTemplateDeletionWithoutAccessToken()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
            )
            .andExpect(status().isUnauthorized());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = FALSE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void rejectsChartOfAccountTemplateDeletionWithoutDeletePermission()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        String authorization = "Bearer " + loginAsDefaultUser();

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden());

        Long count = jdbcTemplate.queryForObject("""
            SELECT COUNT(*)
            FROM chart_of_account_templates
            WHERE id = ?
                AND is_active = FALSE
                AND deleted_date IS NULL
            """,
            Long.class,
            templateId
        );

        assertThat(count).isEqualTo(1L);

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
    void returnsChartOfAccountTemplateCreatedChangeHistoryForAuthorizedAdmin()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "code": "COMPANY",
                "name": "公司會計科目範本",
                "note": "適用於公司及企業組織"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isCreated());

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").isNumber())
            .andExpect(jsonPath("$[0].chartOfAccountTemplateId")
                .value(templateId))
            .andExpect(jsonPath("$[0].changeTypeCode").value("CREATED"))
            .andExpect(jsonPath("$[0].changeTypeName").value("建立會計科目範本"))
            .andExpect(jsonPath("$[0].changedByUserId").value(100))
            .andExpect(jsonPath("$[0].changedByUserName").isNotEmpty())
            .andExpect(jsonPath("$[0].previous").value(nullValue()))
            .andExpect(jsonPath("$[0].current.code").value("COMPANY"))
            .andExpect(jsonPath("$[0].current.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$[0].current.note").value("適用於公司及企業組織"))
            .andExpect(jsonPath("$[0].current.active").value(true))
            .andExpect(jsonPath("$[0].current.deletedDate").value(nullValue()))
            .andExpect(jsonPath("$[0].changedDate").exists());
    }

    @Test
    void returnsChartOfAccountTemplateUpdatedChangeHistoryForAuthorizedAdmin()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_UPDATE"
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "name": "新版基礎會計科目範本",
                "note": "更新後的會計科目範本說明"
            }
            """;

        mockMvc.perform(
                put(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk());

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").isNumber())
            .andExpect(jsonPath("$[0].chartOfAccountTemplateId")
                .value(templateId))
            .andExpect(jsonPath("$[0].changeTypeCode").value("UPDATED"))
            .andExpect(jsonPath("$[0].changeTypeName").value("修改會計科目範本"))
            .andExpect(jsonPath("$[0].changedByUserId").value(100))
            .andExpect(jsonPath("$[0].changedByUserName").isNotEmpty())

            .andExpect(jsonPath("$[0].previous.code").value("BASIC"))
            .andExpect(jsonPath("$[0].previous.name").value("基礎會計科目範本"))
            .andExpect(jsonPath("$[0].previous.note").value("工作區共用的基礎會計科目"))
            .andExpect(jsonPath("$[0].previous.active").value(true))
            .andExpect(jsonPath("$[0].previous.deletedDate").value(nullValue()))

            .andExpect(jsonPath("$[0].current.code").value("BASIC"))
            .andExpect(jsonPath("$[0].current.name").value("新版基礎會計科目範本"))
            .andExpect(jsonPath("$[0].current.note").value("更新後的會計科目範本說明"))
            .andExpect(jsonPath("$[0].current.active").value(true))
            .andExpect(jsonPath("$[0].current.deletedDate").value(nullValue()))

            .andExpect(jsonPath("$[0].changedDate").exists());
    }

    @Test
    void returnsChartOfAccountTemplateDeactivatedChangeHistoryForAuthorizedAdmin()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": false
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk());

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").isNumber())
            .andExpect(jsonPath("$[0].chartOfAccountTemplateId")
                .value(templateId))
            .andExpect(jsonPath("$[0].changeTypeCode").value("DEACTIVATED"))
            .andExpect(jsonPath("$[0].changeTypeName").value("停用會計科目範本"))
            .andExpect(jsonPath("$[0].changedByUserId").value(100))
            .andExpect(jsonPath("$[0].changedByUserName").isNotEmpty())

            .andExpect(jsonPath("$[0].previous.code").value("COMPANY"))
            .andExpect(jsonPath("$[0].previous.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$[0].previous.note").value("適用於公司及企業組織"))
            .andExpect(jsonPath("$[0].previous.active").value(true))
            .andExpect(jsonPath("$[0].previous.deletedDate").value(nullValue()))

            .andExpect(jsonPath("$[0].current.code").value("COMPANY"))
            .andExpect(jsonPath("$[0].current.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$[0].current.note").value("適用於公司及企業組織"))
            .andExpect(jsonPath("$[0].current.active").value(false))
            .andExpect(jsonPath("$[0].current.deletedDate").value(nullValue()))

            .andExpect(jsonPath("$[0].changedDate").exists());
    }

    @Test
    void returnsChartOfAccountTemplateReactivatedChangeHistoryForAuthorizedAdmin()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE"
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String requestBody = """
            {
                "active": true
            }
            """;

        mockMvc.perform(
                patch(PATH + "/{templateId}/status", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk());

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").isNumber())
            .andExpect(jsonPath("$[0].chartOfAccountTemplateId")
                .value(templateId))
            .andExpect(jsonPath("$[0].changeTypeCode").value("REACTIVATED"))
            .andExpect(jsonPath("$[0].changeTypeName").value("恢復啟用會計科目範本"))
            .andExpect(jsonPath("$[0].changedByUserId").value(100))
            .andExpect(jsonPath("$[0].changedByUserName").isNotEmpty())

            .andExpect(jsonPath("$[0].previous.code").value("COMPANY"))
            .andExpect(jsonPath("$[0].previous.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$[0].previous.note").value("適用於公司及企業組織"))
            .andExpect(jsonPath("$[0].previous.active").value(false))
            .andExpect(jsonPath("$[0].previous.deletedDate").value(nullValue()))

            .andExpect(jsonPath("$[0].current.code").value("COMPANY"))
            .andExpect(jsonPath("$[0].current.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$[0].current.note").value("適用於公司及企業組織"))
            .andExpect(jsonPath("$[0].current.active").value(true))
            .andExpect(jsonPath("$[0].current.deletedDate").value(nullValue()))

            .andExpect(jsonPath("$[0].changedDate").exists());
    }

    @Test
    void returnsChartOfAccountTemplateDeletedChangeHistoryForAuthorizedAdmin()
        throws Exception {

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

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_DELETE"
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                delete(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNoContent());

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].id").isNumber())
            .andExpect(jsonPath("$[0].chartOfAccountTemplateId")
                .value(templateId))
            .andExpect(jsonPath("$[0].changeTypeCode").value("DELETED"))
            .andExpect(jsonPath("$[0].changeTypeName").value("軟刪除會計科目範本"))
            .andExpect(jsonPath("$[0].changedByUserId").value(100))
            .andExpect(jsonPath("$[0].changedByUserName").isNotEmpty())

            .andExpect(jsonPath("$[0].previous.code").value("COMPANY"))
            .andExpect(jsonPath("$[0].previous.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$[0].previous.note").value("適用於公司及企業組織"))
            .andExpect(jsonPath("$[0].previous.active").value(false))
            .andExpect(jsonPath("$[0].previous.deletedDate").value(nullValue()))

            .andExpect(jsonPath("$[0].current.code").value("COMPANY"))
            .andExpect(jsonPath("$[0].current.name").value("公司會計科目範本"))
            .andExpect(jsonPath("$[0].current.note").value("適用於公司及企業組織"))
            .andExpect(jsonPath("$[0].current.active").value(false))
            .andExpect(jsonPath("$[0].current.deletedDate").exists())

            .andExpect(jsonPath("$[0].changedDate").exists());
    }

    @Test
    void returnsChartOfAccountTemplateChangeHistoryOrderedByChangedDateAndId()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_template_change_logs (
                chart_of_account_template_id,
                chart_of_account_template_change_type_id,
                changed_by_user_id,
                new_code, new_name, new_is_active,
                changed_date
            )
            SELECT ?, id, 100,
                'BASIC', '第二筆異動', TRUE,
                '2026-12-18 12:00:00'
            FROM chart_of_account_template_change_types
            WHERE code = 'UPDATED'
            """,
            templateId
        );

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_template_change_logs (
                chart_of_account_template_id,
                chart_of_account_template_change_type_id,
                changed_by_user_id,
                new_code, new_name, new_is_active,
                changed_date
            )
            SELECT ?, id, 100,
                'BASIC', '第一筆異動', TRUE,
                '2026-12-17 12:00:00'
            FROM chart_of_account_template_change_types
            WHERE code = 'CREATED'
            """,
            templateId
        );

        jdbcTemplate.update("""
            INSERT INTO chart_of_account_template_change_logs (
                chart_of_account_template_id,
                chart_of_account_template_change_type_id,
                changed_by_user_id,
                new_code, new_name, new_is_active,
                changed_date
            )
            SELECT ?, id, 100,
                'BASIC', '第三筆異動', TRUE,
                '2026-12-18 12:00:00'
            FROM chart_of_account_template_change_types
            WHERE code = 'UPDATED'
            """,
            templateId
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(3))

            .andExpect(jsonPath("$[0].current.name").value("第三筆異動"))
            .andExpect(jsonPath("$[1].current.name").value("第二筆異動"))
            .andExpect(jsonPath("$[2].current.name").value("第一筆異動"));
    }

    @Test
    void returnsChangeHistoryOnlyForRequestedChartOfAccountTemplate()
        throws Exception {

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CREATE"
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        String companyRequestBody = """
            {
                "code": "COMPANY",
                "name": "公司會計科目範本"
            }
            """;

        String familyRequestBody = """
            {
                "code": "FAMILY",
                "name": "家庭會計科目範本"
            }
            """;

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(companyRequestBody)
            )
            .andExpect(status().isCreated());

        mockMvc.perform(
                post(PATH)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(familyRequestBody)
            )
            .andExpect(status().isCreated());

        Long companyTemplateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'COMPANY'
            """,
            Long.class
        );

        Long familyTemplateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'FAMILY'
            """,
            Long.class
        );

        mockMvc.perform(
                get(PATH + "/{templateId}/history", companyTemplateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].chartOfAccountTemplateId")
                .value(companyTemplateId))
            .andExpect(jsonPath("$[0].changeTypeCode").value("CREATED"))
            .andExpect(jsonPath("$[0].current.code").value("COMPANY"));

        mockMvc.perform(
                get(PATH + "/{templateId}/history", familyTemplateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].chartOfAccountTemplateId")
                .value(familyTemplateId))
            .andExpect(jsonPath("$[0].changeTypeCode").value("CREATED"))
            .andExpect(jsonPath("$[0].current.code").value("FAMILY"));
    }

    @Test
    void returnsEmptyChartOfAccountTemplateChangeHistory()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$").isArray())
            .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void rejectsChartOfAccountTemplateChangeHistoryNotFound()
        throws Exception {

        Long templateId = 999999L;

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.code")
                .value("CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND"))
            .andExpect(jsonPath("$.message")
                .value("找不到指定的會計科目範本"));
    }

    @Test
    void rejectsChartOfAccountTemplateChangeHistoryWithoutAccessToken()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
            )
            .andExpect(status().isUnauthorized());
    }

    @Test
    void rejectsChartOfAccountTemplateChangeHistoryWithoutReadPermission()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        String authorization = "Bearer " + loginAsDefaultUser();

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden());
    }

    @Test
    void rejectsChartOfAccountTemplateChangeHistoryWithOnlyTemplateReadPermission()
        throws Exception {

        Long templateId = jdbcTemplate.queryForObject("""
            SELECT id
            FROM chart_of_account_templates
            WHERE code = 'BASIC'
            """,
            Long.class
        );

        assignPermissionToRole(
            "ADMIN",
            "CHART_OF_ACCOUNT_TEMPLATE_READ"
        );

        String authorization = "Bearer " + loginAsAdmin();

        mockMvc.perform(
                get(PATH + "/{templateId}", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isOk());

        mockMvc.perform(
                get(PATH + "/{templateId}/history", templateId)
                    .header(HttpHeaders.AUTHORIZATION, authorization)
            )
            .andExpect(status().isForbidden());
    }

    private void insertChartOfAccountTemplateManagementPermissions() {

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

        int insertedCount = jdbcTemplate.update("""
            INSERT INTO permissions (
                permission_type_id,
                code, name, is_active,
                created_date, updated_date
            )
            SELECT pt.id, fixture.code, fixture.name, TRUE,
                CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
            FROM permission_types pt
            CROSS JOIN (
                SELECT
                    'CHART_OF_ACCOUNT_TEMPLATE_READ' AS code,
                    '查看會計科目範本' AS name
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_TEMPLATE_CREATE',
                    '建立會計科目範本'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_TEMPLATE_UPDATE',
                    '修改會計科目範本'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE',
                    '變更會計科目範本啟用狀態'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_TEMPLATE_DELETE',
                    '軟刪除會計科目範本'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_TEMPLATE_ITEM_CREATE',
                    '新增範本科目'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_TEMPLATE_ITEM_UPDATE',
                    '修改範本科目'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_TEMPLATE_ITEM_STATUS_UPDATE',
                    '變更範本科目啟用狀態'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_TEMPLATE_ITEM_DELETE',
                    '軟刪除範本科目'
                UNION ALL SELECT
                    'CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ',
                    '查看會計科目範本異動紀錄'
            ) fixture
            WHERE pt.code = 'CHART_OF_ACCOUNT_TEMPLATE'
            """);

        assertThat(insertedCount).isEqualTo(10);
    }

    private void assignPermissionToRole(
        String roleCode,
        String permissionCode
    ) {
        int insertedCount = jdbcTemplate.update("""
            INSERT INTO role_permissions (
                role_id,
                permission_id,
                is_active,
                created_date,
                updated_date
            )
            SELECT
                r.id,
                p.id,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM roles r
            CROSS JOIN permissions p
            WHERE r.code = ?
                AND p.code = ?
            """,
            roleCode,
            permissionCode
        );

        assertThat(insertedCount).isEqualTo(1);
    }

    private String loginAsAdmin() throws Exception {

        int insertedCount = jdbcTemplate.update("""
            INSERT INTO user_roles (
                user_id,
                role_id,
                is_active,
                created_date,
                updated_date
            )
            SELECT
                u.id,
                r.id,
                TRUE,
                CURRENT_TIMESTAMP,
                CURRENT_TIMESTAMP
            FROM users u
            CROSS JOIN roles r
            WHERE u.id = 100
                AND r.code = 'ADMIN'
            """);

        assertThat(insertedCount).isEqualTo(1);

        return loginAsDefaultUser();
    }

    private String loginAsDefaultUser() throws Exception {

        String requestBody = """
            {
                "email": "test@example.com",
                "password": "Password123!"
            }
            """;

        MvcResult loginResult = mockMvc.perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .content(requestBody)
            )
            .andExpect(status().isOk())
            .andReturn();

        return JsonPath.read(
            loginResult.getResponse().getContentAsString(),
            "$.accessToken"
        );
    }
}
