package com.williamhsieh.financeapp.workspace.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.workspace.entity.WorkspaceMemberRole;

public interface WorkspaceMemberRoleRepository
    extends JpaRepository<WorkspaceMemberRole, Long> {

    Optional<WorkspaceMemberRole> findByCodeAndActiveTrueAndDeletedDateIsNull(
        String code
    );
}
