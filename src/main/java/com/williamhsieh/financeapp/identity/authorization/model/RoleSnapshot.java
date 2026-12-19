package com.williamhsieh.financeapp.identity.authorization.model;

import java.time.LocalDateTime;

import com.williamhsieh.financeapp.identity.authorization.entity.Role;

public record RoleSnapshot(

    String name,
    String note,
    boolean active,
    LocalDateTime deletedDate

) {
    public static RoleSnapshot from(Role role) {

        return new RoleSnapshot(
            role.getName(),
            role.getNote(),
            role.isActive(),
            role.getDeletedDate()
        );
    }
}
