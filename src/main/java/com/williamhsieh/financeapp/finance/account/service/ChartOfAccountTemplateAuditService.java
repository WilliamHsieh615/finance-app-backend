package com.williamhsieh.financeapp.finance.account.service;

import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplate;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplateChangeLog;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountTemplateChangeType;
import com.williamhsieh.financeapp.finance.account.model.ChartOfAccountTemplateSnapshot;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountTemplateChangeLogRepository;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountTemplateChangeTypeRepository;
import com.williamhsieh.financeapp.identity.user.entity.User;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;

@Service
public class ChartOfAccountTemplateAuditService {

    private final ChartOfAccountTemplateChangeTypeRepository
        chartOfAccountTemplateChangeTypeRepository;

    private final ChartOfAccountTemplateChangeLogRepository
        chartOfAccountTemplateChangeLogRepository;

    private final UserRepository userRepository;

    public ChartOfAccountTemplateAuditService(
        ChartOfAccountTemplateChangeTypeRepository chartOfAccountTemplateChangeTypeRepository,
        ChartOfAccountTemplateChangeLogRepository chartOfAccountTemplateChangeLogRepository,
        UserRepository userRepository
    ) {
        this.chartOfAccountTemplateChangeTypeRepository =
            chartOfAccountTemplateChangeTypeRepository;

        this.chartOfAccountTemplateChangeLogRepository =
            chartOfAccountTemplateChangeLogRepository;

        this.userRepository = userRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordChange(
        ChartOfAccountTemplate chartOfAccountTemplate,
        String changeTypeCode,
        Long changedByUserId,
        ChartOfAccountTemplateSnapshot previousSnapshot,
        ChartOfAccountTemplateSnapshot newSnapshot
    ) {
        Objects.requireNonNull(
            newSnapshot, "異動後快照不可為空"
        );

        // 沒有實際資料異動時，不建立歷程。
        if (Objects.equals(previousSnapshot, newSnapshot)) {
            return;
        }

        ChartOfAccountTemplateChangeType chartOfAccountTemplateChangeType =
            chartOfAccountTemplateChangeTypeRepository
                .findByCodeAndActiveTrueAndDeletedDateIsNull(
                    changeTypeCode
                )
                .orElseThrow(() -> new IllegalStateException(
                    "找不到可用的會計科目範本異動類型：" + changeTypeCode
                ));

        User changedByUser = changedByUserId == null
            ? null
            : userRepository.getReferenceById(changedByUserId);

        ChartOfAccountTemplateChangeLog chartOfAccountTemplateChangeLog =
            new ChartOfAccountTemplateChangeLog(
                chartOfAccountTemplate,
                chartOfAccountTemplateChangeType,
                changedByUser,
                previousSnapshot,
                newSnapshot
            );

        chartOfAccountTemplateChangeLogRepository.save(
            chartOfAccountTemplateChangeLog
        );
    }
}
