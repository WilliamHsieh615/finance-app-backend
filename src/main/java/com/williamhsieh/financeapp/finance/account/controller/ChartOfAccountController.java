package com.williamhsieh.financeapp.finance.account.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.DeleteMapping;

import jakarta.validation.Valid;

import com.williamhsieh.financeapp.finance.account.dto.response.ChartOfAccountResponse;
import com.williamhsieh.financeapp.finance.account.service.ChartOfAccountService;
import com.williamhsieh.financeapp.identity.authentication.security.AuthenticatedUserIdResolver;
import com.williamhsieh.financeapp.finance.account.dto.request.CreateChartOfAccountRequest;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountRequest;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountStatusRequest;
import com.williamhsieh.financeapp.finance.account.dto.response.ChartOfAccountChangeLogResponse;
import com.williamhsieh.financeapp.finance.account.service.ChartOfAccountChangeHistoryService;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/chart-of-accounts")
public class ChartOfAccountController {

    private final ChartOfAccountService chartOfAccountService;
    private final AuthenticatedUserIdResolver authenticatedUserIdResolver;
    private final ChartOfAccountChangeHistoryService
    chartOfAccountChangeHistoryService;

    public ChartOfAccountController(
        ChartOfAccountService chartOfAccountService,
        AuthenticatedUserIdResolver authenticatedUserIdResolver,
        ChartOfAccountChangeHistoryService chartOfAccountChangeHistoryService
    ) {
        this.chartOfAccountService = chartOfAccountService;
        this.authenticatedUserIdResolver = authenticatedUserIdResolver;
        this.chartOfAccountChangeHistoryService = chartOfAccountChangeHistoryService;
    }

    @GetMapping
    public ResponseEntity<List<ChartOfAccountResponse>> getChartOfAccounts(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        List<ChartOfAccountResponse> response =
            chartOfAccountService.getChartOfAccounts(
                userId, workspaceId
            );

        return ResponseEntity.ok(response);
    }

    @PostMapping
    public ResponseEntity<ChartOfAccountResponse> createChartOfAccount(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @Valid @RequestBody CreateChartOfAccountRequest request
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        ChartOfAccountResponse response =
            chartOfAccountService.createChartOfAccount(
                userId, workspaceId, request
            );

        return ResponseEntity
            .status(HttpStatus.CREATED)
            .body(response);
    }

    @PutMapping("/{chartOfAccountId}")
    public ResponseEntity<ChartOfAccountResponse> updateChartOfAccount(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("chartOfAccountId") Long chartOfAccountId,
        @Valid @RequestBody UpdateChartOfAccountRequest request
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        ChartOfAccountResponse response =
            chartOfAccountService.updateChartOfAccount(
                userId, workspaceId, chartOfAccountId, request
            );

        return ResponseEntity.ok(response);
    }

    @PatchMapping("/{chartOfAccountId}/status")
    public ResponseEntity<ChartOfAccountResponse> updateChartOfAccountStatus(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("chartOfAccountId") Long chartOfAccountId,
        @Valid @RequestBody UpdateChartOfAccountStatusRequest request
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        ChartOfAccountResponse response =
            chartOfAccountService.updateChartOfAccountStatus(
                userId, workspaceId, chartOfAccountId, request
            );

        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{chartOfAccountId}")
    public ResponseEntity<Void> softDeleteChartOfAccount(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("chartOfAccountId") Long chartOfAccountId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        chartOfAccountService.softDeleteChartOfAccount(
            userId, workspaceId, chartOfAccountId
        );

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{chartOfAccountId}/history")
    public ResponseEntity<List<ChartOfAccountChangeLogResponse>>
        getChartOfAccountChangeHistory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("workspaceId") Long workspaceId,
            @PathVariable("chartOfAccountId") Long chartOfAccountId
        ) {
            Long userId = authenticatedUserIdResolver.resolve(jwt);

            List<ChartOfAccountChangeLogResponse> response =
                chartOfAccountChangeHistoryService
                    .getChartOfAccountChangeHistory(
                        userId, workspaceId, chartOfAccountId
                    );

            return ResponseEntity.ok(response);
        }
}
