package com.williamhsieh.financeapp.workspace.dto.response;

import com.williamhsieh.financeapp.workspace.entity.Workspace;
import com.williamhsieh.financeapp.workspace.entity.WorkspaceMember;

public record WorkspaceResponse(
    Long id,
    String workspaceTypeCode,
    String name,
    String note,
    boolean active,
    String memberRoleCode
) {

    public static WorkspaceResponse from(WorkspaceMember member) {
        Workspace workspace = member.getWorkspace();

        return new WorkspaceResponse(
            workspace.getId(),
            workspace.getWorkspaceType().getCode(),
            workspace.getName(),
            workspace.getNote(),
            workspace.isActive(),
            member.getWorkspaceMemberRole().getCode()
        );
    }
}
