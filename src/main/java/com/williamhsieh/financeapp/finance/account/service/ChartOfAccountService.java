package com.williamhsieh.financeapp.finance.account.service;

import java.util.List;
import java.util.Locale;
import java.time.LocalDateTime;

import jakarta.persistence.EntityManager;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.dto.response.ChartOfAccountResponse;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountRepository;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.workspace.service.WorkspaceAuthorizationService;
import com.williamhsieh.financeapp.finance.account.dto.request.CreateChartOfAccountRequest;
import com.williamhsieh.financeapp.finance.account.entity.AccountClass;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccount;
import com.williamhsieh.financeapp.finance.account.repository.AccountClassRepository;
import com.williamhsieh.financeapp.workspace.entity.Workspace;
import com.williamhsieh.financeapp.workspace.repository.WorkspaceRepository;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountRequest;
import com.williamhsieh.financeapp.finance.account.repository.AccountRepository;
import com.williamhsieh.financeapp.finance.transaction.repository.TransactionEntryRepository;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateChartOfAccountStatusRequest;
import com.williamhsieh.financeapp.finance.account.constant.ChartOfAccountChangeTypeCodes;
import com.williamhsieh.financeapp.finance.account.model.ChartOfAccountSnapshot;

@Service
public class ChartOfAccountService {

    private final ChartOfAccountRepository chartOfAccountRepository;
    private final UserRepository userRepository;
    private final WorkspaceAuthorizationService workspaceAuthorizationService;
    private final AccountClassRepository accountClassRepository;
    private final WorkspaceRepository workspaceRepository;
    private final EntityManager entityManager;
    private final AccountRepository accountRepository;
    private final TransactionEntryRepository transactionEntryRepository;
    private final ChartOfAccountAuditService chartOfAccountAuditService;

    public ChartOfAccountService(
        ChartOfAccountRepository chartOfAccountRepository,
        UserRepository userRepository,
        WorkspaceAuthorizationService workspaceAuthorizationService,
        AccountClassRepository accountClassRepository,
        WorkspaceRepository workspaceRepository,
        EntityManager entityManager,
        AccountRepository accountRepository,
        TransactionEntryRepository transactionEntryRepository,
        ChartOfAccountAuditService chartOfAccountAuditService
    ) {
        this.chartOfAccountRepository = chartOfAccountRepository;
        this.userRepository = userRepository;
        this.workspaceAuthorizationService = workspaceAuthorizationService;
        this.accountClassRepository = accountClassRepository;
        this.workspaceRepository = workspaceRepository;
        this.entityManager = entityManager;
        this.accountRepository = accountRepository;
        this.transactionEntryRepository = transactionEntryRepository;
        this.chartOfAccountAuditService = chartOfAccountAuditService;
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

    @Transactional
    public ChartOfAccountResponse createChartOfAccount(
        Long userId,
        Long workspaceId,
        CreateChartOfAccountRequest request
    ) {
        if (!userRepository
            .existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
                userId, "ACTIVE"
            )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCOUNT_NOT_ACTIVE",
                "帳號目前無法建立會計科目"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "CHART_OF_ACCOUNT_CREATE"
        );

        Workspace workspace = workspaceRepository
            .findByIdAndActiveTrueAndDeletedDateIsNull(workspaceId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "WORKSPACE_NOT_FOUND",
                "找不到可用的工作區"
            ));

        AccountClass accountClass = accountClassRepository
            .findByIdAndActiveTrueAndDeletedDateIsNull(
                request.accountClassId()
            )
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "ACCOUNT_CLASS_NOT_FOUND",
                "找不到可用的會計科目類別"
            ));

        String code = request.code()
            .strip()
            .toUpperCase(Locale.ROOT);

        if (chartOfAccountRepository.existsByWorkspace_IdAndCode(
            workspaceId, code
        )) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CHART_OF_ACCOUNT_CODE_ALREADY_EXISTS",
                "此工作區已存在相同代碼的會計科目"
            );
        }

        String name = request.name().strip();

        String note = request.note();
        note = note == null || note.isBlank()
            ? null
            : note.strip();

        ChartOfAccount chartOfAccount = new ChartOfAccount(
            workspace,
            accountClass,
            code,
            name,
            note,
            false
        );

        ChartOfAccount savedChartOfAccount =
            chartOfAccountRepository.saveAndFlush(chartOfAccount);

        entityManager.refresh(savedChartOfAccount);

        ChartOfAccountSnapshot newSnapshot =
            ChartOfAccountSnapshot.from(savedChartOfAccount);

        chartOfAccountAuditService.recordChange(
            savedChartOfAccount,
            ChartOfAccountChangeTypeCodes.CREATED,
            userId,
            null,
            newSnapshot
        );

        return ChartOfAccountResponse.from(savedChartOfAccount);
    }

    @Transactional
    public ChartOfAccountResponse updateChartOfAccount(
        Long userId,
        Long workspaceId,
        Long chartOfAccountId,
        UpdateChartOfAccountRequest request
    ) {
        if (!userRepository
            .existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
                userId, "ACTIVE"
            )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCOUNT_NOT_ACTIVE",
                "帳號目前無法修改會計科目"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "CHART_OF_ACCOUNT_UPDATE"
        );

        ChartOfAccount chartOfAccount = chartOfAccountRepository
            .findByIdAndWorkspace_IdAndDeletedDateIsNull(
                chartOfAccountId, workspaceId
            )
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "CHART_OF_ACCOUNT_NOT_FOUND",
                "找不到指定的會計科目"
            ));

        ChartOfAccountSnapshot previousSnapshot =
            ChartOfAccountSnapshot.from(chartOfAccount);

        String code = request.code()
            .strip()
            .toUpperCase(Locale.ROOT);

        boolean codeChanged =
            !chartOfAccount.getCode().equals(code);

        boolean accountClassChanged =
            !chartOfAccount.getAccountClass().getId()
                .equals(request.accountClassId());

        if (codeChanged || accountClassChanged) {

            if (chartOfAccount.isSystem()) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "SYSTEM_CHART_OF_ACCOUNT_IMMUTABLE",
                    "系統科目不可修改代碼或會計科目類別"
                );
            }

            if (accountRepository.existsByChartOfAccount_Id(
                    chartOfAccountId
                )
                || transactionEntryRepository.existsByChartOfAccount_Id(
                    chartOfAccountId
                )) {

                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "CHART_OF_ACCOUNT_IN_USE",
                    "已被使用的科目不可修改代碼或會計科目類別"
                );
            }
        }

        if (codeChanged) {
            if (chartOfAccountRepository
                .existsByWorkspace_IdAndCodeAndIdNot(
                    workspaceId, code, chartOfAccountId
                )) {

                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "CHART_OF_ACCOUNT_CODE_ALREADY_EXISTS",
                    "此工作區已存在相同代碼的會計科目"
                );
            }

            chartOfAccount.setCode(code);
        }

        if (accountClassChanged) {
            AccountClass accountClass = accountClassRepository
                .findByIdAndActiveTrueAndDeletedDateIsNull(
                    request.accountClassId()
                )
                .orElseThrow(() -> new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "ACCOUNT_CLASS_NOT_FOUND",
                    "找不到可用的會計科目類別"
                ));

            chartOfAccount.setAccountClass(accountClass);
        }

        chartOfAccount.setName(request.name().strip());

        String note = request.note();
        note = note == null || note.isBlank()
            ? null
            : note.strip();

        chartOfAccount.setNote(note);

        ChartOfAccountSnapshot newSnapshot =
            ChartOfAccountSnapshot.from(chartOfAccount);

        // 實際資料有異動時才寫入歷程。
        chartOfAccountAuditService.recordChange(
            chartOfAccount,
            ChartOfAccountChangeTypeCodes.UPDATED,
            userId,
            previousSnapshot,
            newSnapshot
        );

        entityManager.flush();
        entityManager.refresh(chartOfAccount);

        return ChartOfAccountResponse.from(chartOfAccount);
    }

    @Transactional
    public ChartOfAccountResponse updateChartOfAccountStatus(
        Long userId,
        Long workspaceId,
        Long chartOfAccountId,
        UpdateChartOfAccountStatusRequest request
    ) {
        if (!userRepository
            .existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
                userId, "ACTIVE"
            )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCOUNT_NOT_ACTIVE",
                "帳號目前無法變更會計科目狀態"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "CHART_OF_ACCOUNT_STATUS_UPDATE"
        );

        ChartOfAccount chartOfAccount = chartOfAccountRepository
            .findByIdAndWorkspace_IdAndDeletedDateIsNull(
                chartOfAccountId, workspaceId
            )
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "CHART_OF_ACCOUNT_NOT_FOUND",
                "找不到指定的會計科目"
            ));

        boolean active = request.active();

        ChartOfAccountSnapshot previousSnapshot =
            ChartOfAccountSnapshot.from(chartOfAccount);

        // 狀態相同時，不執行重複異動。
        if (chartOfAccount.isActive() == active) {
            return ChartOfAccountResponse.from(chartOfAccount);
        }

        if (active) {

            AccountClass accountClass = chartOfAccount.getAccountClass();

            if (!accountClass.isActive()
                || accountClass.getDeletedDate() != null) {

                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "ACCOUNT_CLASS_UNAVAILABLE",
                    "會計科目類別目前不可用"
                );
            }

            chartOfAccount.activate();

        } else {

            if (chartOfAccount.isSystem()) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "SYSTEM_CHART_OF_ACCOUNT_CANNOT_BE_DEACTIVATED",
                    "系統預設會計科目不可停用"
                );
            }

            if (accountRepository
                .existsByChartOfAccount_IdAndActiveTrueAndDeletedDateIsNull(
                    chartOfAccountId
                )) {

                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "CHART_OF_ACCOUNT_HAS_ACTIVE_ACCOUNTS",
                    "此會計科目仍有啟用中的帳戶使用"
                );
            }

            chartOfAccount.deactivate();
        }

        ChartOfAccountSnapshot newSnapshot =
            ChartOfAccountSnapshot.from(chartOfAccount);

        String changeTypeCode = active
            ? ChartOfAccountChangeTypeCodes.REACTIVATED
            : ChartOfAccountChangeTypeCodes.DEACTIVATED;

        chartOfAccountAuditService.recordChange(
            chartOfAccount,
            changeTypeCode,
            userId,
            previousSnapshot,
            newSnapshot
        );

        entityManager.flush();
        entityManager.refresh(chartOfAccount);

        return ChartOfAccountResponse.from(chartOfAccount);
    }

    @Transactional
    public void softDeleteChartOfAccount(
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
                "帳號目前無法刪除會計科目"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "CHART_OF_ACCOUNT_DELETE"
        );

        ChartOfAccount chartOfAccount = chartOfAccountRepository
            .findByIdAndWorkspace_IdAndDeletedDateIsNull(
                chartOfAccountId, workspaceId
            )
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "CHART_OF_ACCOUNT_NOT_FOUND",
                "找不到指定的會計科目"
            ));

        if (chartOfAccount.isSystem()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "SYSTEM_CHART_OF_ACCOUNT_CANNOT_BE_DELETED",
                "系統預設會計科目不可刪除"
            );
        }

        if (chartOfAccount.isActive()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CHART_OF_ACCOUNT_MUST_BE_INACTIVE",
                "請先停用會計科目再執行刪除"
            );
        }

        if (accountRepository.existsByChartOfAccount_Id(
                chartOfAccountId
            )
            || transactionEntryRepository.existsByChartOfAccount_Id(
                chartOfAccountId
            )) {

            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CHART_OF_ACCOUNT_IN_USE",
                "此會計科目已有帳戶或交易分錄引用，不可刪除"
            );
        }

        ChartOfAccountSnapshot previousSnapshot =
            ChartOfAccountSnapshot.from(chartOfAccount);

        chartOfAccount.softDelete(LocalDateTime.now());

        ChartOfAccountSnapshot newSnapshot =
            ChartOfAccountSnapshot.from(chartOfAccount);

        chartOfAccountAuditService.recordChange(
            chartOfAccount,
            ChartOfAccountChangeTypeCodes.DELETED,
            userId,
            previousSnapshot,
            newSnapshot
        );
    }
}