package com.williamhsieh.financeapp.identity.authorization.service;

import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.identity.authorization.entity.Role;
import com.williamhsieh.financeapp.identity.authorization.entity.RoleChangeLog;
import com.williamhsieh.financeapp.identity.authorization.entity.RoleChangeType;
import com.williamhsieh.financeapp.identity.authorization.model.RoleSnapshot;
import com.williamhsieh.financeapp.identity.authorization.repository.RoleChangeLogRepository;
import com.williamhsieh.financeapp.identity.authorization.repository.RoleChangeTypeRepository;
import com.williamhsieh.financeapp.identity.user.entity.User;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;

@Service
public class RoleChangeAuditService {

    private final RoleChangeTypeRepository roleChangeTypeRepository;
    private final RoleChangeLogRepository roleChangeLogRepository;
    private final UserRepository userRepository;

    public RoleChangeAuditService(
        RoleChangeTypeRepository roleChangeTypeRepository,
        RoleChangeLogRepository roleChangeLogRepository,
        UserRepository userRepository
    ) {
        this.roleChangeTypeRepository = roleChangeTypeRepository;
        this.roleChangeLogRepository = roleChangeLogRepository;
        this.userRepository = userRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordCreated(
        Role role,
        Long changedByUserId,
        String changeTypeCode
    ) {
        recordChange(
            role,
            changedByUserId,
            changeTypeCode,
            null,
            RoleSnapshot.from(role)
        );
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordChanged(
        Role role,
        Long changedByUserId,
        String changeTypeCode,
        RoleSnapshot previousSnapshot
    ) {
        recordChange(
            role,
            changedByUserId,
            changeTypeCode,
            previousSnapshot,
            RoleSnapshot.from(role)
        );
    }

    private void recordChange(
        Role role,
        Long changedByUserId,
        String changeTypeCode,
        RoleSnapshot previousSnapshot,
        RoleSnapshot newSnapshot
    ) {
        if (Objects.equals(previousSnapshot, newSnapshot)) {
            return;
        }

        RoleChangeType changeType = roleChangeTypeRepository
            .findByCodeAndActiveTrueAndDeletedDateIsNull(
                changeTypeCode
            )
            .orElseThrow(() -> new IllegalStateException(
                "找不到啟用中的角色異動類型：" + changeTypeCode
            ));

        User changedByUser = null;

        if (changedByUserId != null) {
            changedByUser = userRepository
                .findByIdAndDeletedDateIsNull(changedByUserId)
                .orElseThrow(() -> new IllegalStateException(
                    "找不到執行角色異動的使用者"
                ));
        }

        RoleChangeLog roleChangeLog = new RoleChangeLog(
            role,
            changeType,
            changedByUser,
            previousSnapshot,
            newSnapshot
        );

        roleChangeLogRepository.save(roleChangeLog);
    }
}