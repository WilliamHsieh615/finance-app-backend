package com.williamhsieh.financeapp.finance.account.controller;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.williamhsieh.financeapp.finance.account.dto.response.AccountTypeOptionResponse;
import com.williamhsieh.financeapp.finance.account.service.AccountTypeQueryService;
import com.williamhsieh.financeapp.identity.authentication.security.AuthenticatedUserIdResolver;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/ledgers/{ledgerId}/account-types")
public class AccountTypeController {

    private final AccountTypeQueryService accountTypeQueryService;
    private final AuthenticatedUserIdResolver authenticatedUserIdResolver;

    public AccountTypeController(
        AccountTypeQueryService accountTypeQueryService,
        AuthenticatedUserIdResolver authenticatedUserIdResolver
    ) {
        this.accountTypeQueryService = accountTypeQueryService;
        this.authenticatedUserIdResolver = authenticatedUserIdResolver;
    }

    @GetMapping
    public ResponseEntity<List<AccountTypeOptionResponse>> getAccountTypeOptions(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        return ResponseEntity.ok(
            accountTypeQueryService.getAccountTypeOptions(userId, workspaceId, ledgerId)
        );
    }
}
