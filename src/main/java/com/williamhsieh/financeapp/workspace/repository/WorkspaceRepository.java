package com.williamhsieh.financeapp.workspace.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.williamhsieh.financeapp.workspace.entity.Workspace;

public interface WorkspaceRepository extends JpaRepository<Workspace, Long> {
}
