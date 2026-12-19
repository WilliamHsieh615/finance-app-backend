package com.williamhsieh.financeapp.identity.authorization.service;

import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.identity.authorization.entity.Permission;
import com.williamhsieh.financeapp.identity.authorization.entity.PermissionChangeLog;
import com.williamhsieh.financeapp.identity.authorization.entity.PermissionChangeType;
import com.williamhsieh.financeapp.identity.authorization.entity.PermissionType;
import com.williamhsieh.financeapp.identity.authorization.model.PermissionSnapshot;
import com.williamhsieh.financeapp.identity.authorization.repository.PermissionChangeLogRepository;
import com.williamhsieh.financeapp.identity.authorization.repository.PermissionChangeTypeRepository;
import com.williamhsieh.financeapp.identity.authorization.repository.PermissionTypeRepository;
import com.williamhsieh.financeapp.identity.user.entity.User;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;

@Service
public class PermissionChangeAuditService {

    private final PermissionChangeTypeRepository
        permissionChangeTypeRepository;

    private final PermissionChangeLogRepository
        permissionChangeLogRepository;

    private final PermissionTypeRepository permissionTypeRepository;
    private final UserRepository userRepository;

    public PermissionChangeAuditService(
        PermissionChangeTypeRepository permissionChangeTypeRepository,
        PermissionChangeLogRepository permissionChangeLogRepository,
        PermissionTypeRepository permissionTypeRepository,
        UserRepository userRepository
    ) {
        this.permissionChangeTypeRepository =
            permissionChangeTypeRepository;

        this.permissionChangeLogRepository =
            permissionChangeLogRepository;

        this.permissionTypeRepository = permissionTypeRepository;
        this.userRepository = userRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordCreated(
        Permission permission,
        Long changedByUserId,
        String changeTypeCode
    ) {
        recordChange(
            permission,
            changedByUserId,
            changeTypeCode,
            null,
            PermissionSnapshot.from(permission)
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordChanged(
        Permission permission,
        Long changedByUserId,
        String changeTypeCode,
        PermissionSnapshot previousSnapshot
    ) {
        recordChange(
            permission,
            changedByUserId,
            changeTypeCode,
            previousSnapshot,
            PermissionSnapshot.from(permission)
        );
    }

    private void recordChange(
        Permission permission,
        Long changedByUserId,
        String changeTypeCode,
        PermissionSnapshot previousSnapshot,
        PermissionSnapshot newSnapshot
    ) {
        if (Objects.equals(previousSnapshot, newSnapshot)) {
            return;
        }

        PermissionChangeType changeType =
            permissionChangeTypeRepository
                .findByCodeAndActiveTrueAndDeletedDateIsNull(
                    changeTypeCode
                )
                .orElseThrow(() -> new IllegalStateException(
                    "找不到啟用中的權限異動類型：" + changeTypeCode
                ));

        User changedByUser = null;

        if (changedByUserId != null) {
            changedByUser = userRepository
                .findByIdAndDeletedDateIsNull(changedByUserId)
                .orElseThrow(() -> new IllegalStateException(
                    "找不到執行權限異動的使用者"
                ));
        }

        PermissionType previousPermissionType =
            resolvePermissionType(previousSnapshot);

        PermissionType newPermissionType =
            resolvePermissionType(newSnapshot);

        PermissionChangeLog permissionChangeLog =
            new PermissionChangeLog(
                permission,
                changeType,
                changedByUser,
                previousPermissionType,
                newPermissionType,
                previousSnapshot,
                newSnapshot
            );

        permissionChangeLogRepository.save(permissionChangeLog);
    }

    private PermissionType resolvePermissionType(
        PermissionSnapshot snapshot
    ) {
        if (snapshot == null) {
            return null;
        }

        return permissionTypeRepository.getReferenceById(
            Objects.requireNonNull(snapshot.permissionTypeId())
        );
    }
}