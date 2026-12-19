package com.williamhsieh.financeapp.finance.account.service;

import java.util.List;
import java.time.LocalDateTime;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.dto.request.CreateAccountRequest;
import com.williamhsieh.financeapp.finance.account.dto.response.AccountResponse;
import com.williamhsieh.financeapp.finance.account.entity.Account;
import com.williamhsieh.financeapp.finance.account.entity.AccountType;
import com.williamhsieh.financeapp.finance.account.repository.AccountRepository;
import com.williamhsieh.financeapp.finance.account.repository.AccountTypeRepository;
import com.williamhsieh.financeapp.finance.ledger.entity.Ledger;
import com.williamhsieh.financeapp.finance.ledger.repository.LedgerRepository;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;
import com.williamhsieh.financeapp.reference.currency.entity.Currency;
import com.williamhsieh.financeapp.reference.currency.repository.CurrencyRepository;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.workspace.service.WorkspaceAuthorizationService;
import com.williamhsieh.financeapp.finance.account.dto.request.UpdateAccountRequest;
import com.williamhsieh.financeapp.finance.recurring.repository.RecurringTransactionEntryRepository;
import com.williamhsieh.financeapp.finance.transaction.repository.TransactionEntryRepository;
import com.williamhsieh.financeapp.finance.account.repository.AccountOpeningBalanceRepository;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccount;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountRepository;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final AccountTypeRepository accountTypeRepository;
    private final LedgerRepository ledgerRepository;
    private final CurrencyRepository currencyRepository;
    private final UserRepository userRepository;
    private final WorkspaceAuthorizationService workspaceAuthorizationService;
    private final TransactionEntryRepository transactionEntryRepository;
    private final RecurringTransactionEntryRepository recurringTransactionEntryRepository;
    private final AccountOpeningBalanceRepository accountOpeningBalanceRepository;
    private final ChartOfAccountRepository chartOfAccountRepository;

    public AccountService(
        AccountRepository accountRepository,
        AccountTypeRepository accountTypeRepository,
        LedgerRepository ledgerRepository,
        CurrencyRepository currencyRepository,
        UserRepository userRepository,
        WorkspaceAuthorizationService workspaceAuthorizationService,
        TransactionEntryRepository transactionEntryRepository,
        RecurringTransactionEntryRepository recurringTransactionEntryRepository,
        AccountOpeningBalanceRepository accountOpeningBalanceRepository,
        ChartOfAccountRepository chartOfAccountRepository
    ) {
        this.accountRepository = accountRepository;
        this.accountTypeRepository = accountTypeRepository;
        this.ledgerRepository = ledgerRepository;
        this.currencyRepository = currencyRepository;
        this.userRepository = userRepository;
        this.workspaceAuthorizationService = workspaceAuthorizationService;
        this.transactionEntryRepository = transactionEntryRepository;
        this.recurringTransactionEntryRepository = recurringTransactionEntryRepository;
        this.accountOpeningBalanceRepository = accountOpeningBalanceRepository;
        this.chartOfAccountRepository = chartOfAccountRepository;
    }

    @Transactional
    public AccountResponse createAccount(
        Long userId,
        Long workspaceId,
        Long ledgerId,
        CreateAccountRequest request
    ) {
        if (!userRepository.existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
            userId, "ACTIVE"
        )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVE", "帳號目前無法建立帳戶"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "ACCOUNT_CREATE"
        );

        Ledger ledger = ledgerRepository
            .findByIdAndWorkspace_IdAndArchivedFalseAndDeletedDateIsNull(
                ledgerId, workspaceId
            )
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "LEDGER_NOT_FOUND", "找不到帳本"
            ));

        if (!ledger.isActive()) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "LEDGER_NOT_ACTIVE", "停用的帳本不可建立帳戶"
            );
        }

        AccountType accountType = accountTypeRepository
            .findByIdAndLedgerType_IdAndActiveTrueAndDeletedDateIsNull(
                request.accountTypeId(), ledger.getLedgerType().getId()
            )
            .filter(candidate -> candidate != null && candidate.isUserCreatable())
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "ACCOUNT_TYPE_NOT_FOUND",
                "找不到適用於此帳本的帳戶類型"
            ));

        Currency currency = currencyRepository
            .findByIdAndDeletedDateIsNull(request.currencyId())
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "CURRENCY_NOT_FOUND", "找不到指定的帳戶幣別"
            ));

        String name = request.name().strip();

        if (accountRepository.existsByLedger_IdAndNameIgnoreCase(ledgerId, name)) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "ACCOUNT_NAME_ALREADY_EXISTS", "此帳本已存在同名帳戶"
            );
        }

        String chartOfAccountCode = switch (accountType.getCode()) {
            case "CASH" -> "CASH_ON_HAND";
            case "BANK" -> "BANK_DEPOSITS";
            case "CREDIT_CARD" -> "CREDIT_CARD_PAYABLE";
            case "E_WALLET" -> "E_WALLET_BALANCE";
            default -> throw new BusinessException(
                HttpStatus.CONFLICT,
                "ACCOUNT_TYPE_CHART_OF_ACCOUNT_NOT_CONFIGURED",
                "此帳戶類型尚未設定預設會計科目"
            );
        };

        ChartOfAccount chartOfAccount = chartOfAccountRepository
            .findByWorkspace_IdAndCodeAndActiveTrueAndDeletedDateIsNull(
                workspaceId, chartOfAccountCode
            )
            .filter(candidate -> candidate.getAccountClass().getId()
                .equals(accountType.getAccountClass().getId()))
            .orElseThrow(() -> new BusinessException(
                HttpStatus.CONFLICT,
                "CHART_OF_ACCOUNT_UNAVAILABLE",
                "此工作區沒有可用且類別相符的預設會計科目"
            ));

        Account account = new Account(
            ledger, accountType, chartOfAccount, currency, name
        );

        account.setLegalName(normalizeOptionalText(request.legalName()));
        account.setNote(normalizeOptionalText(request.note()));

        return AccountResponse.from(accountRepository.save(account));
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> getLedgerAccounts(
        Long userId,
        Long workspaceId,
        Long ledgerId
    ) {
        Ledger ledger = requireReadableLedger(userId, workspaceId, ledgerId);

        return accountRepository
            .findAllByLedger_IdAndDeletedDateIsNullOrderByNameAscIdAsc(ledger.getId())
            .stream()
            .map(AccountResponse::from)
            .toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse getLedgerAccount(
        Long userId,
        Long workspaceId,
        Long ledgerId,
        Long accountId
    ) {
        Ledger ledger = requireReadableLedger(userId, workspaceId, ledgerId);

        return accountRepository
            .findByIdAndLedger_IdAndDeletedDateIsNull(accountId, ledger.getId())
            .map(AccountResponse::from)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "找不到帳戶"
            ));
    }

    @Transactional
    public AccountResponse updateAccount(
        Long userId,
        Long workspaceId,
        Long ledgerId,
        Long accountId,
        UpdateAccountRequest request
    ) {
        if (!userRepository.existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
            userId, "ACTIVE"
        )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVE", "帳號目前無法修改帳戶"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "ACCOUNT_UPDATE"
        );

        Ledger ledger = ledgerRepository
            .findByIdAndWorkspace_IdAndArchivedFalseAndDeletedDateIsNull(
                ledgerId, workspaceId
            )
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "LEDGER_NOT_FOUND", "找不到帳本"
            ));

        if (!ledger.isActive()) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "LEDGER_NOT_ACTIVE", "停用的帳本不可修改帳戶"
            );
        }

        Account account = accountRepository
            .findByIdAndLedger_IdAndDeletedDateIsNull(accountId, ledger.getId())
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "找不到帳戶"
            ));

        String name = request.name().strip();

        if (accountRepository.existsByLedger_IdAndNameIgnoreCaseAndIdNot(
            ledger.getId(), name, account.getId()
        )) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "ACCOUNT_NAME_ALREADY_EXISTS", "此帳本已存在同名帳戶"
            );
        }

        account.setName(name);
        account.setLegalName(normalizeOptionalText(request.legalName()));
        account.setNote(normalizeOptionalText(request.note()));

        return AccountResponse.from(account);
    }

    @Transactional
    public void deactivateAccount(Long userId, Long workspaceId, Long ledgerId, Long accountId) {
        requireAccountForStatusUpdate(userId, workspaceId, ledgerId, accountId)
            .deactivate();
    }

    @Transactional
    public void activateAccount(
        Long userId, Long workspaceId, Long ledgerId, Long accountId
    ) {
        Account account = requireAccountForStatusUpdate(
            userId, workspaceId, ledgerId, accountId
        );

        ChartOfAccount chartOfAccount = account.getChartOfAccount();

        if (!chartOfAccount.isAvailable()
            || !chartOfAccount.getWorkspace().getId().equals(workspaceId)
            || !chartOfAccount.getAccountClass().getId()
                .equals(account.getAccountType().getAccountClass().getId())
            || !chartOfAccount.getAccountClass().isActive()
            || chartOfAccount.getAccountClass().getDeletedDate() != null) {

            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CHART_OF_ACCOUNT_UNAVAILABLE",
                "帳戶關聯的會計科目目前不可用，無法恢復啟用"
            );
        }

        account.activate();
    }

    @Transactional
    public void deleteAccount(Long userId, Long workspaceId, Long ledgerId, Long accountId) {
        if (!userRepository.existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
            userId, "ACTIVE"
        )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVE", "帳號目前無法刪除帳戶"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "ACCOUNT_DELETE"
        );

        Ledger ledger = ledgerRepository
            .findByIdAndWorkspace_IdAndArchivedFalseAndDeletedDateIsNull(ledgerId, workspaceId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "LEDGER_NOT_FOUND", "找不到帳本"
            ));

        if (!ledger.isActive()) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "LEDGER_NOT_ACTIVE", "停用的帳本不可刪除帳戶"
            );
        }

        Account account = accountRepository
            .findByIdAndLedger_IdAndDeletedDateIsNull(accountId, ledger.getId())
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "找不到帳戶"
            ));

        if (account.isActive()) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "ACCOUNT_MUST_BE_INACTIVE", "請先停用帳戶，再執行刪除"
            );
        }

        if (account.getCurrentBalance().signum() != 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "ACCOUNT_BALANCE_NOT_ZERO",
                "目前餘額必須為零才能刪除帳戶"
            );
        }

        if (accountOpeningBalanceRepository.existsById(account.getId())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "ACCOUNT_HAS_OPENING_BALANCE",
                "已有期初入帳紀錄的帳戶不可刪除"
            );
        }

        if (transactionEntryRepository.existsByAccount_Id(account.getId())
            || recurringTransactionEntryRepository.existsByAccount_Id(account.getId())) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "ACCOUNT_HAS_ENTRIES", "有分錄引用的帳戶不可刪除"
            );
        }

        account.softDelete(LocalDateTime.now());
    }

    private String normalizeOptionalText(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private Ledger requireReadableLedger(Long userId, Long workspaceId, Long ledgerId) {
        if (!userRepository.existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
            userId, "ACTIVE"
        )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN,
                "ACCOUNT_NOT_ACTIVE",
                "帳號目前無法查看帳戶"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "ACCOUNT_READ"
        );

        return ledgerRepository
            .findByIdAndWorkspace_IdAndArchivedFalseAndDeletedDateIsNull(
                ledgerId, workspaceId
            )
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "LEDGER_NOT_FOUND", "找不到帳本"
            ));
    }

    private Account requireAccountForStatusUpdate(
        Long userId,
        Long workspaceId,
        Long ledgerId,
        Long accountId
    ) {
        if (!userRepository.existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
            userId, "ACTIVE"
        )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVE", "帳號目前無法變更帳戶狀態"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "ACCOUNT_STATUS_UPDATE"
        );

        Ledger ledger = ledgerRepository
            .findByIdAndWorkspace_IdAndArchivedFalseAndDeletedDateIsNull(ledgerId, workspaceId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "LEDGER_NOT_FOUND", "找不到帳本"
            ));

        if (!ledger.isActive()) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "LEDGER_NOT_ACTIVE", "停用的帳本不可變更帳戶狀態"
            );
        }

        return accountRepository
            .findByIdAndLedger_IdAndDeletedDateIsNull(accountId, ledger.getId())
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "找不到帳戶"
            ));
    }
}
