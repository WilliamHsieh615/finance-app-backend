package com.williamhsieh.financeapp.finance.account.service;

import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.entity.AccountClass;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccount;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountChangeLog;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccountChangeType;
import com.williamhsieh.financeapp.finance.account.model.ChartOfAccountSnapshot;
import com.williamhsieh.financeapp.finance.account.repository.AccountClassRepository;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountChangeLogRepository;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountChangeTypeRepository;
import com.williamhsieh.financeapp.identity.user.entity.User;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;

@Service
public class ChartOfAccountAuditService {

    private final ChartOfAccountChangeTypeRepository
        chartOfAccountChangeTypeRepository;

    private final ChartOfAccountChangeLogRepository
        chartOfAccountChangeLogRepository;

    private final AccountClassRepository accountClassRepository;
    private final UserRepository userRepository;

    public ChartOfAccountAuditService(
        ChartOfAccountChangeTypeRepository chartOfAccountChangeTypeRepository,
        ChartOfAccountChangeLogRepository chartOfAccountChangeLogRepository,
        AccountClassRepository accountClassRepository,
        UserRepository userRepository
    ) {
        this.chartOfAccountChangeTypeRepository =
            chartOfAccountChangeTypeRepository;

        this.chartOfAccountChangeLogRepository =
            chartOfAccountChangeLogRepository;

        this.accountClassRepository = accountClassRepository;
        this.userRepository = userRepository;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void recordChange(
        ChartOfAccount chartOfAccount,
        String changeTypeCode,
        Long changedByUserId,
        ChartOfAccountSnapshot previousSnapshot,
        ChartOfAccountSnapshot newSnapshot
    ) {
        Objects.requireNonNull(
            newSnapshot, "異動後快照不可為空"
        );

        // 沒有實際資料異動時，不建立歷程。
        if (Objects.equals(previousSnapshot, newSnapshot)) {
            return;
        }

        ChartOfAccountChangeType chartOfAccountChangeType =
            chartOfAccountChangeTypeRepository
                .findByCodeAndActiveTrueAndDeletedDateIsNull(
                    changeTypeCode
                )
                .orElseThrow(() -> new IllegalStateException(
                    "找不到可用的會計科目異動類型：" + changeTypeCode
                ));

        User changedByUser = changedByUserId == null
            ? null
            : userRepository.getReferenceById(changedByUserId);

        AccountClass previousAccountClass =
            resolveAccountClass(previousSnapshot);

        AccountClass newAccountClass =
            resolveAccountClass(newSnapshot);

        ChartOfAccountChangeLog chartOfAccountChangeLog =
            new ChartOfAccountChangeLog(
                chartOfAccount,
                chartOfAccountChangeType,
                changedByUser,
                previousAccountClass,
                newAccountClass,
                previousSnapshot,
                newSnapshot
            );

        chartOfAccountChangeLogRepository.save(
            chartOfAccountChangeLog
        );
    }

    private AccountClass resolveAccountClass(
        ChartOfAccountSnapshot snapshot
    ) {
        if (snapshot == null) {
            return null;
        }

        return accountClassRepository.getReferenceById(
            Objects.requireNonNull(snapshot.accountClassId())
        );
    }
}
