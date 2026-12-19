package com.williamhsieh.financeapp.identity.authorization.model;

import java.time.LocalDateTime;

import com.williamhsieh.financeapp.identity.authorization.entity.Permission;

public record PermissionSnapshot(

    Long permissionTypeId,
    String name,
    String note,
    boolean active,
    LocalDateTime deletedDate

) {
    public static PermissionSnapshot from(
        Permission permission
    ) {
        return new PermissionSnapshot(
            permission.getPermissionType().getId(),
            permission.getName(),
            permission.getNote(),
            permission.isActive(),
            permission.getDeletedDate()
        );
    }
}
