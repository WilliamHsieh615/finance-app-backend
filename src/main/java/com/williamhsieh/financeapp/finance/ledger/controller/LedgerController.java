package com.williamhsieh.financeapp.finance.ledger.controller;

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

import com.williamhsieh.financeapp.finance.ledger.dto.request.CreateLedgerRequest;
import com.williamhsieh.financeapp.finance.ledger.dto.response.LedgerResponse;
import com.williamhsieh.financeapp.finance.ledger.service.LedgerService;
import com.williamhsieh.financeapp.identity.authentication.security.AuthenticatedUserIdResolver;
import com.williamhsieh.financeapp.finance.ledger.dto.request.UpdateLedgerRequest;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/workspaces/{workspaceId}/ledgers")
public class LedgerController {

    private final LedgerService ledgerService;
    private final AuthenticatedUserIdResolver authenticatedUserIdResolver;

    public LedgerController(
        LedgerService ledgerService,
        AuthenticatedUserIdResolver authenticatedUserIdResolver
    ) {
        this.ledgerService = ledgerService;
        this.authenticatedUserIdResolver = authenticatedUserIdResolver;
    }

    @PostMapping
    public ResponseEntity<LedgerResponse> createLedger(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @Valid @RequestBody CreateLedgerRequest request
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);
        LedgerResponse response = ledgerService.createLedger(
            userId, workspaceId, request
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<LedgerResponse>> getWorkspaceLedgers(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        return ResponseEntity.ok(
            ledgerService.getWorkspaceLedgers(userId, workspaceId)
        );
    }

    @GetMapping("/{ledgerId}")
    public ResponseEntity<LedgerResponse> getWorkspaceLedger(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        return ResponseEntity.ok(
            ledgerService.getWorkspaceLedger(userId, workspaceId, ledgerId)
        );
    }

    @PutMapping("/{ledgerId}")
    public ResponseEntity<LedgerResponse> updateLedger(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId,
        @Valid @RequestBody UpdateLedgerRequest request
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        return ResponseEntity.ok(
            ledgerService.updateLedger(userId, workspaceId, ledgerId, request)
        );
    }

    @PostMapping("/{ledgerId}/archive")
    public ResponseEntity<Void> archiveLedger(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);
        ledgerService.archiveLedger(userId, workspaceId, ledgerId);

        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{ledgerId}/unarchive")
    public ResponseEntity<Void> unarchiveLedger(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);
        ledgerService.unarchiveLedger(userId, workspaceId, ledgerId);

        return ResponseEntity.noContent().build();
    }

    @GetMapping("/archived")
    public ResponseEntity<List<LedgerResponse>> getArchivedWorkspaceLedgers(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);

        return ResponseEntity.ok(
            ledgerService.getArchivedWorkspaceLedgers(userId, workspaceId)
        );
    }

    @DeleteMapping("/{ledgerId}")
    public ResponseEntity<Void> deleteLedger(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId,
        @PathVariable("ledgerId") Long ledgerId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);
        ledgerService.deleteLedger(userId, workspaceId, ledgerId);

        return ResponseEntity.noContent().build();
    }
}
