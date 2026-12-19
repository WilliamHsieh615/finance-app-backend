package com.williamhsieh.financeapp.finance.account.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.dto.response.ChartOfAccountChangeLogResponse;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountChangeLogRepository;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountRepository;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.workspace.service.WorkspaceAuthorizationService;

@Service
public class ChartOfAccountChangeHistoryService {

    private final ChartOfAccountRepository chartOfAccountRepository;
    private final ChartOfAccountChangeLogRepository
        chartOfAccountChangeLogRepository;
    private final UserRepository userRepository;
    private final WorkspaceAuthorizationService workspaceAuthorizationService;

    public ChartOfAccountChangeHistoryService(
        ChartOfAccountRepository chartOfAccountRepository,
        ChartOfAccountChangeLogRepository chartOfAccountChangeLogRepository,
        UserRepository userRepository,
        WorkspaceAuthorizationService workspaceAuthorizationService
    ) {
        this.chartOfAccountRepository = chartOfAccountRepository;

        this.chartOfAccountChangeLogRepository =
            chartOfAccountChangeLogRepository;

        this.userRepository = userRepository;

        this.workspaceAuthorizationService =
            workspaceAuthorizationService;
    }

    @Transactional(readOnly = true)
    public List<ChartOfAccountChangeLogResponse> getChartOfAccountChangeHistory(
        Long userId,
        Long workspaceId,
        Long chartOfAccountId
    ) {
        if (!userRepository
            .existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
                userId, "ACTIVE"
            )) {

            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCOUNT_NOT_ACTIVE",
                "帳號目前無法查看會計科目異動歷程"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId,
            userId,
            "CHART_OF_ACCOUNT_CHANGE_LOG_READ"
        );

        if (!chartOfAccountRepository.existsByIdAndWorkspace_Id(
            chartOfAccountId, workspaceId
        )) {
            throw new BusinessException(
                HttpStatus.NOT_FOUND,
                "CHART_OF_ACCOUNT_NOT_FOUND",
                "找不到指定的會計科目"
            );
        }

        return chartOfAccountChangeLogRepository
            .findAllByChartOfAccount_IdAndChartOfAccount_Workspace_IdOrderByChangedDateDescIdDesc(
                chartOfAccountId,
                workspaceId
            )
            .stream()
            .map(ChartOfAccountChangeLogResponse::from)
            .toList();
    }
}
