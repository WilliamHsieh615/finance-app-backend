package com.williamhsieh.financeapp.finance.account.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.dto.response.ChartOfAccountTemplateChangeLogResponse;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountTemplateChangeLogRepository;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountTemplateRepository;
import com.williamhsieh.financeapp.identity.authorization.constant.PermissionCodes;
import com.williamhsieh.financeapp.identity.authorization.service.PermissionAccessPolicy;
import com.williamhsieh.financeapp.shared.exception.BusinessException;

@Service
public class ChartOfAccountTemplateChangeHistoryService {

    private final ChartOfAccountTemplateRepository
        chartOfAccountTemplateRepository;

    private final ChartOfAccountTemplateChangeLogRepository
        chartOfAccountTemplateChangeLogRepository;

    private final PermissionAccessPolicy permissionAccessPolicy;

    public ChartOfAccountTemplateChangeHistoryService(
        ChartOfAccountTemplateRepository chartOfAccountTemplateRepository,
        ChartOfAccountTemplateChangeLogRepository chartOfAccountTemplateChangeLogRepository,
        PermissionAccessPolicy permissionAccessPolicy
    ) {
        this.chartOfAccountTemplateRepository =
            chartOfAccountTemplateRepository;

        this.chartOfAccountTemplateChangeLogRepository =
            chartOfAccountTemplateChangeLogRepository;

        this.permissionAccessPolicy = permissionAccessPolicy;
    }

    @Transactional(readOnly = true)
    public List<ChartOfAccountTemplateChangeLogResponse>
        getChartOfAccountTemplateChangeHistory(
            Long userId,
            Long templateId
        ) {
            permissionAccessPolicy.requirePermission(
                userId,
                PermissionCodes.CHART_OF_ACCOUNT_TEMPLATE_CHANGE_LOG_READ
            );

            if (!chartOfAccountTemplateRepository.existsById(
                templateId
            )) {
                throw new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "CHART_OF_ACCOUNT_TEMPLATE_NOT_FOUND",
                    "找不到指定的會計科目範本"
                );
            }

            return chartOfAccountTemplateChangeLogRepository
                .findAllByChartOfAccountTemplate_IdOrderByChangedDateDescIdDesc(
                    templateId
                )
                .stream()
                .map(ChartOfAccountTemplateChangeLogResponse::from)
                .toList();
        }
}
