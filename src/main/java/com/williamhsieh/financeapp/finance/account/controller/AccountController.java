package com.williamhsieh.financeapp.finance.account.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.DeleteMapping;

import com.williamhsieh.financeapp.finance.account.dto.request.CreateAccountRequest;
import com.williamhsieh.financeapp.finance.account.dto.response.AccountResponse;
import com.williamhsieh.financeapp.finance.account.service.AccountService;
import com.williamhsieh.financeapp.identity.authentication.security.AuthenticatedUserIdResolver;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateAccountRequest;
import com.williamhsieh.financeapp.finance.account.dto.request.PostAccountOpeningBalanceRequest;
import com.williamhsieh.financeapp.finance.account.service.AccountOpeningBalanceService;
import com.williamhsieh.financeapp.finance.account.dto.response.AccountOpeningBalanceResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/ledgers/{ledgerId}/accounts")
public class AccountController {

    private final AccountService accountService;
    private final AuthenticatedUserIdResolver authenticatedUserIdResolver;
    private final AccountOpeningBalanceService accountOpeningBalanceService;

    public AccountController(
        AccountService accountService,
        AuthenticatedUserIdResolver authenticatedUserIdResolver,
        AccountOpeningBalanceService accountOpeningBalanceService
    ) {
        this.accountService = accountService;
        this.authenticatedUserIdResolver = authenticatedUserIdResolver;
        this.accountOpeningBalanceService = accountOpeningBalanceService;
    }

    @PostMapping
    public ResponseEntity<AccountResponse> createAccount(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId,
        @Valid @RequestBody CreateAccountRequest request
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        AccountResponse response =
            accountService.createAccount(userId, workspaceId, ledgerId, request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<AccountResponse>> getLedgerAccounts(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        return ResponseEntity.ok(
            accountService.getLedgerAccounts(userId, workspaceId, ledgerId)
        );
    }

    @GetMapping("/{accountId}")
    public ResponseEntity<AccountResponse> getLedgerAccount(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId,
        @PathVariable("accountId") Long accountId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        return ResponseEntity.ok(
            accountService.getLedgerAccount(userId, workspaceId, ledgerId, accountId)
        );
    }

    @PutMapping("/{accountId}")
    public ResponseEntity<AccountResponse> updateAccount(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId,
        @PathVariable("accountId") Long accountId,
        @Valid @RequestBody UpdateAccountRequest request
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        return ResponseEntity.ok(
            accountService.updateAccount(userId, workspaceId, ledgerId, accountId, request)
        );
    }

    @PostMapping("/{accountId}/deactivate")
    public ResponseEntity<Void> deactivateAccount(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId,
        @PathVariable("accountId") Long accountId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);
        accountService.deactivateAccount(userId, workspaceId, ledgerId, accountId);

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{accountId}/activate")
    public ResponseEntity<Void> activateAccount(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId,
        @PathVariable("accountId") Long accountId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);
        accountService.activateAccount(userId, workspaceId, ledgerId, accountId);

        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{accountId}")
    public ResponseEntity<Void> deleteAccount(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId,
        @PathVariable("accountId") Long accountId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);
        accountService.deleteAccount(userId, workspaceId, ledgerId, accountId);

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{accountId}/opening-balance")
    public ResponseEntity<Void> postOpeningBalance(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId,
        @PathVariable("accountId") Long accountId,
        @Valid @RequestBody PostAccountOpeningBalanceRequest request
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        accountOpeningBalanceService.postOpeningBalance(
            userId, workspaceId, ledgerId, accountId, request
        );

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{accountId}/opening-balance")
    public ResponseEntity<AccountOpeningBalanceResponse> getOpeningBalance(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId,
        @PathVariable("accountId") Long accountId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        AccountOpeningBalanceResponse response =
            accountOpeningBalanceService.getOpeningBalance(
                userId, workspaceId, ledgerId, accountId
            );

        return ResponseEntity.ok(response);
    }
}
