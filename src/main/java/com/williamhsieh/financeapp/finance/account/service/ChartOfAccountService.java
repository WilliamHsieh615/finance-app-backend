package com.williamhsieh.financeapp.finance.account.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.dto.response.ChartOfAccountResponse;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountRepository;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.workspace.service.WorkspaceAuthorizationService;

@Service
public class ChartOfAccountService {

    private final ChartOfAccountRepository chartOfAccountRepository;
    private final UserRepository userRepository;
    private final WorkspaceAuthorizationService workspaceAuthorizationService;

    public ChartOfAccountService(
        ChartOfAccountRepository chartOfAccountRepository,
        UserRepository userRepository,
        WorkspaceAuthorizationService workspaceAuthorizationService
    ) {
        this.chartOfAccountRepository = chartOfAccountRepository;
        this.userRepository = userRepository;
        this.workspaceAuthorizationService = workspaceAuthorizationService;
    }

    @Transactional(readOnly = true)
    public List<ChartOfAccountResponse> getChartOfAccounts(
        Long userId,
        Long workspaceId
    ) {
        if (!userRepository
            .existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
                userId, "ACTIVE"
            )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCOUNT_NOT_ACTIVE",
                "帳號目前無法查看會計科目"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "CHART_OF_ACCOUNT_READ"
        );

        return chartOfAccountRepository
            .findAllByWorkspace_IdAndDeletedDateIsNullOrderByCodeAsc(
                workspaceId
            )
            .stream()
            .map(ChartOfAccountResponse::from)
            .toList();
    }
}