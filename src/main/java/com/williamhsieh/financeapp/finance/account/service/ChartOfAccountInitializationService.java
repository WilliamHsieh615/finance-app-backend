package com.williamhsieh.financeapp.finance.account.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.entity.AccountClass;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccount;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplate;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplateItem;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountRepository;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountTemplateRepository;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountTemplateItemRepository;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.workspace.entity.Workspace;
import com.williamhsieh.financeapp.finance.account.constant.RequiredChartOfAccounts;
import com.williamhsieh.financeapp.finance.account.constant.ChartOfAccountChangeTypeCodes;
import com.williamhsieh.financeapp.finance.account.model.ChartOfAccountSnapshot;
import com.williamhsieh.financeapp.finance.account.constant.ChartOfAccountTemplateCodes;

@Service
public class ChartOfAccountInitializationService {

    private final ChartOfAccountRepository chartOfAccountRepository;
    private final ChartOfAccountTemplateRepository chartOfAccountTemplateRepository;
    private final ChartOfAccountTemplateItemRepository chartOfAccountTemplateItemRepository;
    private final ChartOfAccountAuditService chartOfAccountAuditService;

    public ChartOfAccountInitializationService(
        ChartOfAccountRepository chartOfAccountRepository,
        ChartOfAccountTemplateRepository chartOfAccountTemplateRepository,
        ChartOfAccountTemplateItemRepository chartOfAccountTemplateItemRepository,
        ChartOfAccountAuditService chartOfAccountAuditService
    ) {
        this.chartOfAccountRepository = chartOfAccountRepository;
        this.chartOfAccountTemplateRepository = chartOfAccountTemplateRepository;
        this.chartOfAccountTemplateItemRepository = chartOfAccountTemplateItemRepository;
        this.chartOfAccountAuditService = chartOfAccountAuditService;
    }

    @Transactional
    public void initializeDefaultChartOfAccounts(Workspace workspace) {

        ChartOfAccountTemplate chartOfAccountTemplate =
            chartOfAccountTemplateRepository
                .findByCodeAndActiveTrueAndDeletedDateIsNull(
                    ChartOfAccountTemplateCodes.BASIC
                )
                .orElseThrow(() -> new BusinessException(
                    HttpStatus.CONFLICT,
                    "CHART_OF_ACCOUNT_TEMPLATE_UNAVAILABLE",
                    "找不到可用的預設會計科目範本"
                ));

        List<ChartOfAccountTemplateItem> chartOfAccountTemplateItems =
            chartOfAccountTemplateItemRepository
                .findAllByChartOfAccountTemplate_IdAndActiveTrueAndDeletedDateIsNullOrderByIdAsc(
                    chartOfAccountTemplate.getId()
                );

        if (chartOfAccountTemplateItems.isEmpty()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CHART_OF_ACCOUNT_TEMPLATE_EMPTY",
                "預設會計科目範本沒有可用的科目"
            );
        }

        validateRequiredChartOfAccounts(chartOfAccountTemplateItems);

        for (ChartOfAccountTemplateItem chartOfAccountTemplateItem
            : chartOfAccountTemplateItems) {

            initializeChartOfAccount(
                workspace,
                chartOfAccountTemplateItem
            );
        }
    }

    private void initializeChartOfAccount(
        Workspace workspace,
        ChartOfAccountTemplateItem chartOfAccountTemplateItem
    ) {
        AccountClass accountClass =
            chartOfAccountTemplateItem.getAccountClass();

        if (!accountClass.isActive()
            || accountClass.getDeletedDate() != null) {

            throw new BusinessException(
                HttpStatus.CONFLICT,
                "ACCOUNT_CLASS_UNAVAILABLE",
                "找不到可用的會計科目類別：" + accountClass.getCode()
            );
        }

        if (chartOfAccountRepository.existsByWorkspace_IdAndCode(
            workspace.getId(),
            chartOfAccountTemplateItem.getCode()
        )) {
            return;
        }

        ChartOfAccount chartOfAccount = new ChartOfAccount(
            workspace,
            accountClass,
            chartOfAccountTemplateItem.getCode(),
            chartOfAccountTemplateItem.getName(),
            chartOfAccountTemplateItem.getNote(),
            chartOfAccountTemplateItem.isSystem()
        );

        ChartOfAccount savedChartOfAccount =
            chartOfAccountRepository.save(chartOfAccount);

        ChartOfAccountSnapshot newSnapshot =
            ChartOfAccountSnapshot.from(savedChartOfAccount);

        Long changedByUserId = workspace.getCreatedByUser() == null
            ? null
            : workspace.getCreatedByUser().getId();

        chartOfAccountAuditService.recordChange(
            savedChartOfAccount,
            ChartOfAccountChangeTypeCodes.INITIALIZED,
            changedByUserId,
            null,
            newSnapshot
        );
    }

    private void validateRequiredChartOfAccounts(
        List<ChartOfAccountTemplateItem> chartOfAccountTemplateItems
    ) {
        for (var requiredAccount :
            RequiredChartOfAccounts.REQUIRED_ACCOUNT_CLASSES.entrySet()) {

            boolean exists = chartOfAccountTemplateItems.stream()
                .anyMatch(chartOfAccountTemplateItem ->
                    requiredAccount.getKey().equals(
                        chartOfAccountTemplateItem.getCode()
                    )
                    && requiredAccount.getValue().equals(
                        chartOfAccountTemplateItem.getAccountClass().getCode()
                    )
                    && chartOfAccountTemplateItem.isSystem()
                );

            if (!exists) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "REQUIRED_CHART_OF_ACCOUNT_UNAVAILABLE",
                    "範本缺少有效的必要系統科目：" + requiredAccount.getKey()
                );
            }
        }
    }
}