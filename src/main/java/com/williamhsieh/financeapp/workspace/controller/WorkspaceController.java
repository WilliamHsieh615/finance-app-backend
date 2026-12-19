package com.williamhsieh.financeapp.workspace.controller;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.security.access.prepost.PreAuthorize;

import com.williamhsieh.financeapp.identity.authentication.security.AuthenticatedUserIdResolver;
import com.williamhsieh.financeapp.workspace.dto.request.CreateWorkspaceRequest;
import com.williamhsieh.financeapp.workspace.dto.response.WorkspaceResponse;
import com.williamhsieh.financeapp.workspace.service.WorkspaceService;
import com.williamhsieh.financeapp.identity.authorization.constant.PermissionCodes;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/workspaces")
public class WorkspaceController {

    private final WorkspaceService workspaceService;
    private final AuthenticatedUserIdResolver authenticatedUserIdResolver;

    public WorkspaceController(
        WorkspaceService workspaceService,
        AuthenticatedUserIdResolver authenticatedUserIdResolver
    ) {
        this.workspaceService = workspaceService;
        this.authenticatedUserIdResolver = authenticatedUserIdResolver;
    }

    @PostMapping
    @PreAuthorize(
        "hasAuthority('" +
            PermissionCodes.WORKSPACE_CREATE +
        "')"
    )
    public ResponseEntity<WorkspaceResponse> createWorkspace(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody CreateWorkspaceRequest request
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);
        WorkspaceResponse response =
            workspaceService.createWorkspace(userId, request);

        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<WorkspaceResponse>> getMyWorkspaces(
        @AuthenticationPrincipal Jwt jwt
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);
        return ResponseEntity.ok(workspaceService.getMyWorkspaces(userId));
    }

    @GetMapping("/{workspaceId}")
    public ResponseEntity<WorkspaceResponse> getWorkspace(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("workspaceId") Long workspaceId
    ) {
        Long userId = authenticatedUserIdResolver.resolve(jwt);
        return ResponseEntity.ok(
            workspaceService.getWorkspace(userId, workspaceId)
        );
    }
}
