package com.williamhsieh.financeapp.workspace.service;

import java.util.Locale;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.identity.user.entity.User;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.workspace.dto.request.CreateWorkspaceRequest;
import com.williamhsieh.financeapp.workspace.dto.response.WorkspaceResponse;
import com.williamhsieh.financeapp.workspace.entity.Workspace;
import com.williamhsieh.financeapp.workspace.entity.WorkspaceMember;
import com.williamhsieh.financeapp.workspace.entity.WorkspaceMemberRole;
import com.williamhsieh.financeapp.workspace.entity.WorkspaceType;
import com.williamhsieh.financeapp.workspace.repository.WorkspaceMemberRepository;
import com.williamhsieh.financeapp.workspace.repository.WorkspaceMemberRoleRepository;
import com.williamhsieh.financeapp.workspace.repository.WorkspaceRepository;
import com.williamhsieh.financeapp.workspace.repository.WorkspaceTypeRepository;
import com.williamhsieh.financeapp.finance.account.service.ChartOfAccountInitializationService;
import com.williamhsieh.financeapp.identity.authorization.constant.PermissionCodes;
import com.williamhsieh.financeapp.identity.authorization.service.PermissionAccessPolicy;

@Service
public class WorkspaceService {

    private static final String OWNER_ROLE_CODE = "OWNER";
    private static final String ACTIVE_STATUS_CODE = "ACTIVE";

    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceMemberRepository workspaceMemberRepository;
    private final WorkspaceTypeRepository workspaceTypeRepository;
    private final WorkspaceMemberRoleRepository workspaceMemberRoleRepository;
    private final UserRepository userRepository;
    private final ChartOfAccountInitializationService
    chartOfAccountInitializationService;
    private final PermissionAccessPolicy permissionAccessPolicy;

    public WorkspaceService(
        WorkspaceRepository workspaceRepository,
        WorkspaceMemberRepository workspaceMemberRepository,
        WorkspaceTypeRepository workspaceTypeRepository,
        WorkspaceMemberRoleRepository workspaceMemberRoleRepository,
        UserRepository userRepository,
        ChartOfAccountInitializationService chartOfAccountInitializationService,
        PermissionAccessPolicy permissionAccessPolicy
    ) {
        this.workspaceRepository = workspaceRepository;
        this.workspaceMemberRepository = workspaceMemberRepository;
        this.workspaceTypeRepository = workspaceTypeRepository;
        this.workspaceMemberRoleRepository = workspaceMemberRoleRepository;
        this.userRepository = userRepository;
        this.chartOfAccountInitializationService = chartOfAccountInitializationService;
        this.permissionAccessPolicy = permissionAccessPolicy;
    }

    @Transactional
    public WorkspaceResponse createWorkspace(
        Long userId,
        CreateWorkspaceRequest request
    ) {
        User user = userRepository.findByIdAndDeletedDateIsNull(userId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "USER_NOT_FOUND",
                "找不到使用者"
            ));

        if (!user.isActive()
            || user.getAccountStatus() == null
            || !ACTIVE_STATUS_CODE.equals(user.getAccountStatus().getCode())) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCOUNT_NOT_ACTIVE",
                "帳號目前無法建立工作區"
            );
        }

        permissionAccessPolicy.requirePermission(
            userId,
            PermissionCodes.WORKSPACE_CREATE
        );

        String typeCode = request.workspaceTypeCode()
            .strip()
            .toUpperCase(Locale.ROOT);

        WorkspaceType type = workspaceTypeRepository
            .findByCodeAndActiveTrueAndDeletedDateIsNull(typeCode)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "WORKSPACE_TYPE_NOT_FOUND",
                "找不到可用的工作區類型"
            ));

        WorkspaceMemberRole ownerRole = workspaceMemberRoleRepository
            .findByCodeAndActiveTrueAndDeletedDateIsNull(OWNER_ROLE_CODE)
            .orElseThrow(() -> new IllegalStateException(
                "缺少有效的工作區 OWNER 角色"
            ));

        String note = request.note();
        note = note == null || note.isBlank() ? null : note.strip();

        Workspace workspace = workspaceRepository.save(
            new Workspace(type, user, request.name().strip(), note)
        );

        WorkspaceMember owner = workspaceMemberRepository.save(
            new WorkspaceMember(workspace, user, ownerRole)
        );

        chartOfAccountInitializationService
            .initializeDefaultChartOfAccounts(workspace);

        return WorkspaceResponse.from(owner);
    }

    @Transactional(readOnly = true)
    public List<WorkspaceResponse> getMyWorkspaces(Long userId) {
        return workspaceMemberRepository
            .findVisibleWorkspacesByUserId(userId)
            .stream()
            .map(WorkspaceResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public WorkspaceResponse getWorkspace(Long userId, Long workspaceId) {
        return workspaceMemberRepository
            .findVisibleWorkspaceByIdAndUserId(workspaceId, userId)
            .map(WorkspaceResponse::from)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "WORKSPACE_NOT_FOUND",
                "找不到工作區"
            ));
    }
}
