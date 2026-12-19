package com.williamhsieh.financeapp.finance.account.controller;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;

import com.williamhsieh.financeapp.finance.account.dto.response.ChartOfAccountTemplateResponse;
import com.williamhsieh.financeapp.finance.account.service.ChartOfAccountTemplateManagementService;
import com.williamhsieh.financeapp.identity.authentication.security.AuthenticatedUserIdResolver;
import com.williamhsieh.financeapp.identity.authorization.constant.PermissionCodes;
import com.williamhsieh.financeapp.finance.account.dto.request.CreateChartOfAccountTemplateRequest;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountTemplateRequest;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountTemplateStatusRequest;
import com.williamhsieh.financeapp.finance.account.dto.response.ChartOfAccountTemplateChangeLogResponse;
import com.williamhsieh.financeapp.finance.account.service.ChartOfAccountTemplateChangeHistoryService;

@RestController
@RequestMapping("/api/v1/admin/chart-of-account-templates")
public class ChartOfAccountTemplateManagementController {

    private final ChartOfAccountTemplateManagementService chartOfAccountTemplateManagementService;
    private final AuthenticatedUserIdResolver authenticatedUserIdResolver;
    private final ChartOfAccountTemplateChangeHistoryService chartOfAccountTemplateChangeHistoryService;

    public ChartOfAccountTemplateManagementController(
        ChartOfAccountTemplateManagementService chartOfAccountTemplateManagementService,
        AuthenticatedUserIdResolver authenticatedUserIdResolver,
        ChartOfAccountTemplateChangeHistoryService chartOfAccountTemplateChangeHistoryService
    ) {
        this.chartOfAccountTemplateManagementService =
            chartOfAccountTemplateManagementService;
        this.authenticatedUserIdResolver =
            authenticatedUserIdResolver;
        this.chartOfAccountTemplateChangeHistoryService = chartOfAccountTemplateChangeHistoryService;
    }

    @GetMapping
    @PreAuthorize(
        "hasAuthority('" +
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_READ +
        "')"
    )
    public ResponseEntity<List<ChartOfAccountTemplateResponse>>
        getChartOfAccountTemplates(
            @AuthenticationPrincipal Jwt jwt
        ) {
            Long userId = authenticatedUserIdResolver.resolve(jwt);

            List<ChartOfAccountTemplateResponse> response =
                chartOfAccountTemplateManagementService
                    .getChartOfAccountTemplates(userId);

            return ResponseEntity.ok(response);
        }

    @GetMapping("/{templateId}")
    @PreAuthorize(
        "hasAuthority('" +
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_READ +
        "')"
    )
    public ResponseEntity<ChartOfAccountTemplateResponse>
        getChartOfAccountTemplate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("templateId") Long templateId
        ) {
            Long userId = authenticatedUserIdResolver.resolve(jwt);

            ChartOfAccountTemplateResponse response =
                chartOfAccountTemplateManagementService
                    .getChartOfAccountTemplate(userId, templateId);

            return ResponseEntity.ok(response);
        }

    @PostMapping
    @PreAuthorize(
        "hasAuthority('" +
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_CREATE +
        "')"
    )
    public ResponseEntity<ChartOfAccountTemplateResponse>
        createChartOfAccountTemplate(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateChartOfAccountTemplateRequest request
        ) {
            Long userId = authenticatedUserIdResolver.resolve(jwt);

            ChartOfAccountTemplateResponse response =
                chartOfAccountTemplateManagementService
                    .createChartOfAccountTemplate(userId, request);

            return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
        }

    @PutMapping("/{templateId}")
    @PreAuthorize(
        "hasAuthority('" +
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_UPDATE +
        "')"
    )
    public ResponseEntity<ChartOfAccountTemplateResponse>
        updateChartOfAccountTemplate(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("templateId") Long templateId,
            @Valid @RequestBody UpdateChartOfAccountTemplateRequest request
        ) {
            Long userId = authenticatedUserIdResolver.resolve(jwt);

            ChartOfAccountTemplateResponse response =
                chartOfAccountTemplateManagementService
                    .updateChartOfAccountTemplate(
                        userId,
                        templateId,
                        request
                    );

            return ResponseEntity.ok(response);
        }

    @PatchMapping("/{templateId}/status")
    @PreAuthorize(
        "hasAuthority('" +
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_STATUS_UPDATE +
        "')"
    )
    public ResponseEntity<ChartOfAccountTemplateResponse>
        updateChartOfAccountTemplateStatus(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("templateId") Long templateId,
            @Valid @RequestBody UpdateChartOfAccountTemplateStatusRequest request
        ) {
            Long userId = authenticatedUserIdResolver.resolve(jwt);

            ChartOfAccountTemplateResponse response =
                chartOfAccountTemplateManagementService
                    .updateChartOfAccountTemplateStatus(
                        userId,
                        templateId,
                        request
                    );

            return ResponseEntity.ok(response);
        }

    @DeleteMapping("/{templateId}")
    @PreAuthorize(
        "hasAuthority('" +
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_DELETE +
        "')"
    )
    public ResponseEntity<Void> softDeleteChartOfAccountTemplate(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("templateId") Long templateId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        chartOfAccountTemplateManagementService
            .softDeleteChartOfAccountTemplate(
                userId,
                templateId
            );

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{templateId}/history")
    @PreAuthorize(
        "hasAuthority('" +
            PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ +
        "')"
    )
    public ResponseEntity<List<ChartOfAccountTemplateChangeLogResponse>>
        getChartOfAccountTemplateChangeHistory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("templateId") Long templateId
        ) {
            Long userId = authenticatedUserIdResolver.resolve(jwt);

            List<ChartOfAccountTemplateChangeLogResponse> response =
                chartOfAccountTemplateChangeHistoryService
                    .getChartOfAccountTemplateChangeHistory(
                        userId,
                        templateId
                    );

            return ResponseEntity.ok(response);
        }
}
