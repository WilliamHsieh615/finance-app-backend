package com.williamhsieh.financeapp.workspace.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.workspace.entity.WorkspaceType;

public interface WorkspaceTypeRepository
    extends JpaRepository<WorkspaceType, Long> {

    Optional<WorkspaceType> findByCodeAndActiveTrueAndDeletedDateIsNull(
        String code
    );
}