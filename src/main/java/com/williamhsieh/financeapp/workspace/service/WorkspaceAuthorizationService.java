package com.williamhsieh.financeapp.workspace.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.workspace.repository.WorkspaceMemberRepository;

@Service
public class WorkspaceAuthorizationService {

    private final WorkspaceMemberRepository workspaceMemberRepository;

    public WorkspaceAuthorizationService(
        WorkspaceMemberRepository workspaceMemberRepository
    ) {
        this.workspaceMemberRepository = workspaceMemberRepository;
    }

    @Transactional(readOnly = true)
    public void requirePermission(
        Long workspaceId,
        Long userId,
        String permissionCode
    ) {
        long count = workspaceMemberRepository.countEffectivePermissions(
            workspaceId, userId, permissionCode
        );

        if (count == 0) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "WORKSPACE_PERMISSION_DENIED",
                "你沒有執行此工作區操作的權限"
            );
        }
    }
}
