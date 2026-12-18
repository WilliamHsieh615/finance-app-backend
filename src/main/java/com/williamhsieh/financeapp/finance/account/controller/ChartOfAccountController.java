package com.williamhsieh.financeapp.finance.account.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.williamhsieh.financeapp.finance.account.dto.response.ChartOfAccountResponse;
import com.williamhsieh.financeapp.finance.account.service.ChartOfAccountService;
import com.williamhsieh.financeapp.identity.authentication.security.AuthenticatedUserIdResolver;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/chart-of-accounts")
public class ChartOfAccountController {

    private final ChartOfAccountService chartOfAccountService;
    private final AuthenticatedUserIdResolver authenticatedUserIdResolver;

    public ChartOfAccountController(
        ChartOfAccountService chartOfAccountService,
        AuthenticatedUserIdResolver authenticatedUserIdResolver
    ) {
        this.chartOfAccountService = chartOfAccountService;
        this.authenticatedUserIdResolver = authenticatedUserIdResolver;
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
}
