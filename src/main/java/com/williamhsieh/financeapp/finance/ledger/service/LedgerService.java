package com.williamhsieh.financeapp.finance.ledger.service;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.ledger.dto.request.CreateLedgerRequest;
import com.williamhsieh.financeapp.finance.ledger.dto.response.LedgerResponse;
import com.williamhsieh.financeapp.finance.ledger.entity.Ledger;
import com.williamhsieh.financeapp.finance.ledger.entity.LedgerType;
import com.williamhsieh.financeapp.finance.ledger.repository.LedgerRepository;
import com.williamhsieh.financeapp.finance.ledger.repository.LedgerTypeRepository;
import com.williamhsieh.financeapp.identity.user.entity.User;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;
import com.williamhsieh.financeapp.reference.currency.entity.Currency;
import com.williamhsieh.financeapp.reference.currency.repository.CurrencyRepository;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.workspace.entity.Workspace;
import com.williamhsieh.financeapp.workspace.repository.WorkspaceRepository;
import com.williamhsieh.financeapp.workspace.service.WorkspaceAuthorizationService;
import com.williamhsieh.financeapp.finance.ledger.dto.request.UpdateLedgerRequest;
import com.williamhsieh.financeapp.finance.account.repository.AccountRepository;

@Service
public class LedgerService {

    private static final String ACTIVE_STATUS =
        "ACTIVE";

    private final LedgerRepository ledgerRepository;
    private final LedgerTypeRepository
        ledgerTypeRepository;
    private final CurrencyRepository
        currencyRepository;
    private final UserRepository userRepository;
    private final WorkspaceRepository workspaceRepository;
    private final WorkspaceAuthorizationService workspaceAuthorizationService;
    private final AccountRepository accountRepository;

    public LedgerService(
        LedgerRepository ledgerRepository,
        LedgerTypeRepository ledgerTypeRepository,
        CurrencyRepository currencyRepository,
        UserRepository userRepository,
        WorkspaceRepository workspaceRepository,
        WorkspaceAuthorizationService workspaceAuthorizationService,
        AccountRepository accountRepository
    ) {
        this.ledgerRepository = ledgerRepository;
        this.ledgerTypeRepository = ledgerTypeRepository;
        this.currencyRepository = currencyRepository;
        this.userRepository = userRepository;
        this.workspaceRepository = workspaceRepository;
        this.workspaceAuthorizationService = workspaceAuthorizationService;
        this.accountRepository = accountRepository;
    }

    @Transactional
    public LedgerResponse createLedger(
        Long userId,
        Long workspaceId,
        CreateLedgerRequest request
    ) {
        User user = findActiveUser(userId);

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "LEDGER_CREATE"
        );

        Workspace workspace = workspaceRepository.findById(workspaceId)
            .filter(w -> w.isActive() && w.getDeletedDate() == null)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.FORBIDDEN,
                "WORKSPACE_PERMISSION_DENIED",
                "你沒有執行此工作區操作的權限"
            ));

        LedgerType ledgerType =
            ledgerTypeRepository
                .findByIdAndActiveTrueAndDeletedDateIsNull(
                    request.ledgerTypeId()
                )
                .orElseThrow(() ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "LEDGER_TYPE_NOT_FOUND",
                        "找不到指定的帳本類型"
                    )
                );

        Currency baseCurrency =
            currencyRepository
                .findByIdAndDeletedDateIsNull(
                    request.baseCurrencyId()
                )
                .orElseThrow(() ->
                    new BusinessException(
                        HttpStatus.NOT_FOUND,
                        "CURRENCY_NOT_FOUND",
                        "找不到指定的基準幣別"
                    )
                );

        String normalizedName =
            request.name().trim();

        if (
            ledgerRepository
                .existsByWorkspace_IdAndLedgerType_IdAndNameIgnoreCase(
                    workspaceId,
                    ledgerType.getId(),
                    normalizedName
                )
        ) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "LEDGER_NAME_ALREADY_EXISTS",
                "相同帳本類型下已存在同名帳本"
            );
        }

        Ledger ledger = new Ledger(
            workspace,
            user,
            ledgerType,
            baseCurrency,
            normalizedName
        );

        ledger.setNote(
            normalizeOptionalText(
                request.note()
            )
        );

        Ledger savedLedger =
            ledgerRepository.save(ledger);

        return LedgerResponse.from(savedLedger);
    }

    @Transactional(readOnly = true)
    public List<LedgerResponse> getWorkspaceLedgers(
        Long userId,
        Long workspaceId
    ) {
        findActiveUser(userId);

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "LEDGER_READ"
        );

        return ledgerRepository
            .findAllByWorkspace_IdAndArchivedFalseAndDeletedDateIsNullOrderByCreatedDateDescIdDesc(
                workspaceId
            )
            .stream()
            .map(LedgerResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public LedgerResponse getWorkspaceLedger(
        Long userId,
        Long workspaceId,
        Long ledgerId
    ) {
        findActiveUser(userId);

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "LEDGER_READ"
        );

        return ledgerRepository
            .findByIdAndWorkspace_IdAndArchivedFalseAndDeletedDateIsNull(
                ledgerId, workspaceId
            )
            .map(LedgerResponse::from)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "LEDGER_NOT_FOUND",
                "找不到帳本"
            ));
    }

    @Transactional
    public LedgerResponse updateLedger(
        Long userId,
        Long workspaceId,
        Long ledgerId,
        UpdateLedgerRequest request
    ) {
        findActiveUser(userId);

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "LEDGER_UPDATE"
        );

        Ledger ledger = ledgerRepository
            .findByIdAndWorkspace_IdAndArchivedFalseAndDeletedDateIsNull(
                ledgerId, workspaceId
            )
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "LEDGER_NOT_FOUND",
                "找不到帳本"
            ));

        String normalizedName = request.name().trim();

        if (ledgerRepository
            .existsByWorkspace_IdAndLedgerType_IdAndNameIgnoreCaseAndIdNot(
                workspaceId,
                ledger.getLedgerType().getId(),
                normalizedName,
                ledgerId
            )) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "LEDGER_NAME_ALREADY_EXISTS",
                "相同帳本類型下已存在同名帳本"
            );
        }

        ledger.setName(normalizedName);
        ledger.setNote(normalizeOptionalText(request.note()));

        return LedgerResponse.from(ledger);
    }

    @Transactional
    public void archiveLedger(Long userId, Long workspaceId, Long ledgerId) {
        findActiveUser(userId);

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "LEDGER_ARCHIVE"
        );

        Ledger ledger = ledgerRepository
            .findByIdAndWorkspace_IdAndDeletedDateIsNull(ledgerId, workspaceId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "LEDGER_NOT_FOUND",
                "找不到帳本"
            ));

        ledger.archive(LocalDateTime.now());
    }

    @Transactional
    public void unarchiveLedger(Long userId, Long workspaceId, Long ledgerId) {
        findActiveUser(userId);

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "LEDGER_ARCHIVE"
        );

        Ledger ledger = ledgerRepository
            .findByIdAndWorkspace_IdAndDeletedDateIsNull(ledgerId, workspaceId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "LEDGER_NOT_FOUND",
                "找不到帳本"
            ));

        ledger.unarchive();
    }

    @Transactional
    public void deleteLedger(Long userId, Long workspaceId, Long ledgerId) {
        findActiveUser(userId);

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "LEDGER_DELETE"
        );

        Ledger ledger = ledgerRepository
            .findByIdAndWorkspace_IdAndDeletedDateIsNull(ledgerId, workspaceId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "LEDGER_NOT_FOUND",
                "找不到帳本"
            ));

        if (!ledger.isArchived()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "LEDGER_NOT_ARCHIVED",
                "請先封存帳本，再執行刪除"
            );
        }

        if (accountRepository.existsByLedger_Id(ledgerId)) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "LEDGER_HAS_ACCOUNTS",
                "已有帳戶紀錄的帳本不可刪除"
            );
        }

        ledger.softDelete(LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public List<LedgerResponse> getArchivedWorkspaceLedgers(
        Long userId,
        Long workspaceId
    ) {
        findActiveUser(userId);

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "LEDGER_READ"
        );

        return ledgerRepository
            .findAllByWorkspace_IdAndArchivedTrueAndDeletedDateIsNullOrderByArchivedDateDescIdDesc(
                workspaceId
            )
            .stream()
            .map(LedgerResponse::from)
            .toList();
    }

    private User findActiveUser(
        Long userId
    ) {
        User user = userRepository
            .findByIdAndDeletedDateIsNull(userId)
            .orElseThrow(() ->
                new BusinessException(
                    HttpStatus.NOT_FOUND,
                    "USER_NOT_FOUND",
                    "找不到使用者"
                )
            );

        boolean activeStatus =
            user.getAccountStatus() != null
                && ACTIVE_STATUS.equals(
                    user
                        .getAccountStatus()
                        .getCode()
                );

        if (!user.isActive() || !activeStatus) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCOUNT_NOT_ACTIVE",
                "帳號目前無法建立帳本"
            );
        }

        return user;
    }

    private String normalizeOptionalText(
        String value
    ) {
        if (value == null) {
            return null;
        }

        String normalized = value.trim();

        return normalized.isEmpty()
            ? null
            : normalized;
    }
}
