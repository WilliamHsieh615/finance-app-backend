package com.williamhsieh.financeapp.finance.account.service;

import java.math.BigDecimal;
import java.util.List;
import java.time.LocalDateTime;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.entity.Account;
import com.williamhsieh.financeapp.finance.account.repository.AccountOpeningBalanceRepository;
import com.williamhsieh.financeapp.finance.account.repository.AccountRepository;
import com.williamhsieh.financeapp.finance.ledger.repository.LedgerRepository;
import com.williamhsieh.financeapp.finance.transaction.repository.TransactionEntryRepository;
import com.williamhsieh.financeapp.identity.user.repository.UserRepository;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.workspace.service.WorkspaceAuthorizationService;
import com.williamhsieh.financeapp.finance.transaction.entity.JournalEntry;
import com.williamhsieh.financeapp.finance.transaction.entity.TransactionEntry;
import com.williamhsieh.financeapp.finance.transaction.entity.TransactionType;
import com.williamhsieh.financeapp.finance.transaction.entity.TransactionSource;
import com.williamhsieh.financeapp.finance.transaction.entity.TransactionStatus;
import com.williamhsieh.financeapp.finance.transaction.repository.TransactionSourceRepository;
import com.williamhsieh.financeapp.finance.transaction.repository.TransactionStatusRepository;
import com.williamhsieh.financeapp.finance.transaction.repository.TransactionTypeRepository;
import com.williamhsieh.financeapp.finance.account.dto.request.PostAccountOpeningBalanceRequest;
import com.williamhsieh.financeapp.identity.user.entity.User;
import com.williamhsieh.financeapp.finance.account.entity.AccountOpeningBalance;
import com.williamhsieh.financeapp.finance.transaction.repository.JournalEntryRepository;
import com.williamhsieh.financeapp.finance.validation.EntryBalanceValidator;
import com.williamhsieh.financeapp.finance.account.dto.response.AccountOpeningBalanceResponse;
import com.williamhsieh.financeapp.reference.currency.dto.response.CurrencySummaryResponse;

@Service
public class AccountOpeningBalanceService {

    private final UserRepository userRepository;
    private final WorkspaceAuthorizationService workspaceAuthorizationService;
    private final LedgerRepository ledgerRepository;
    private final AccountRepository accountRepository;
    private final AccountOpeningBalanceRepository accountOpeningBalanceRepository;
    private final TransactionEntryRepository transactionEntryRepository;
    private final TransactionSourceRepository transactionSourceRepository;
    private final TransactionStatusRepository transactionStatusRepository;
    private final TransactionTypeRepository transactionTypeRepository;
    private final OpeningEquityAccountService openingEquityAccountService;
    private final JournalEntryRepository journalEntryRepository;
    private final EntryBalanceValidator entryBalanceValidator;

    public AccountOpeningBalanceService(
        UserRepository userRepository,
        WorkspaceAuthorizationService workspaceAuthorizationService,
        LedgerRepository ledgerRepository,
        AccountRepository accountRepository,
        AccountOpeningBalanceRepository accountOpeningBalanceRepository,
        TransactionEntryRepository transactionEntryRepository,
        TransactionSourceRepository transactionSourceRepository,
        TransactionStatusRepository transactionStatusRepository,
        TransactionTypeRepository transactionTypeRepository,
        OpeningEquityAccountService openingEquityAccountService,
        JournalEntryRepository journalEntryRepository,
        EntryBalanceValidator entryBalanceValidator
    ) {
        this.userRepository = userRepository;
        this.workspaceAuthorizationService = workspaceAuthorizationService;
        this.ledgerRepository = ledgerRepository;
        this.accountRepository = accountRepository;
        this.accountOpeningBalanceRepository = accountOpeningBalanceRepository;
        this.transactionEntryRepository = transactionEntryRepository;
        this.transactionSourceRepository = transactionSourceRepository;
        this.transactionStatusRepository = transactionStatusRepository;
        this.transactionTypeRepository = transactionTypeRepository;
        this.openingEquityAccountService = openingEquityAccountService;
        this.journalEntryRepository = journalEntryRepository;
        this.entryBalanceValidator = entryBalanceValidator;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Account requireAccountForOpeningBalance(
        Long userId, Long workspaceId, Long ledgerId, Long accountId
    ) {
        if (!userRepository.existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
            userId, "ACTIVE"
        )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVE", "帳號目前無法執行期初入帳"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "ACCOUNT_OPENING_BALANCE_POST"
        );

        var ledger = ledgerRepository.findUnarchivedLedgerForUpdate(workspaceId, ledgerId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "LEDGER_NOT_FOUND", "找不到帳本"
            ));

        if (!ledger.isActive()) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "LEDGER_NOT_ACTIVE", "停用的帳本不可執行期初入帳"
            );
        }

        Account account = accountRepository
            .findByIdAndLedgerIdForUpdate(accountId, ledger.getId())
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "找不到帳戶"
            ));

        if (!account.isActive()) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "TARGET_ACCOUNT_NOT_ACTIVE", "停用的帳戶不可執行期初入帳"
            );
        }

        validateAccountChartOfAccount(account, workspaceId);

        if (accountOpeningBalanceRepository.findByAccountIdForUpdate(account.getId()).isPresent()) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "OPENING_BALANCE_ALREADY_POSTED",
                "此帳戶已完成期初入帳"
            );
        }

        var accountType = account.getAccountType();
        String accountClassCode = accountType.getAccountClass().getCode();

        if (accountType.isContra()
            || !("ASSET".equals(accountClassCode) || "LIABILITY".equals(accountClassCode))) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "OPENING_BALANCE_ACCOUNT_TYPE_UNSUPPORTED",
                "目前只支援一般資產與負債帳戶的期初入帳"
            );
        }

        if (transactionEntryRepository
            .existsByAccount_IdAndJournalEntry_PostedDateIsNotNull(account.getId())) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "ACCOUNT_ALREADY_HAS_POSTED_ENTRIES",
                "已有入帳紀錄的帳戶不可再設定期初餘額"
            );
        }

        return account;
    }

    @Transactional
    public void postOpeningBalance(
        Long userId,
        Long workspaceId,
        Long ledgerId,
        Long accountId,
        PostAccountOpeningBalanceRequest request
    ) {
        Account account = requireAccountForOpeningBalance(userId, workspaceId, ledgerId, accountId);

        if (account.getCurrentBalance().signum() != 0) {
            throw new BusinessException(
                HttpStatus.CONFLICT,
                "OPENING_BALANCE_REQUIRES_ZERO_BALANCE",
                "帳戶已有餘額，不可直接覆蓋為期初餘額"
            );
        }

        BigDecimal amount = request.amount();
        BigDecimal currencyUnit = account.getCurrency().getDecimalPlaces();

        if (currencyUnit != null && currencyUnit.signum() > 0
            && amount.remainder(currencyUnit).signum() != 0) {
            throw new BusinessException(
                HttpStatus.BAD_REQUEST,
                "OPENING_BALANCE_AMOUNT_INVALID",
                "期初金額不符合帳戶幣別的最小單位"
            );
        }

        var definitions = requirePostingDefinitions(account.getLedger().getLedgerType().getId());

        Account openingEquityAccount = openingEquityAccountService
            .getOrCreateOpeningEquityAccount(workspaceId, ledgerId, account.getCurrency().getId());

        validateAccountChartOfAccount(
            openingEquityAccount, workspaceId
        );

        if (!"OPENING_BALANCE_EQUITY".equals(
                openingEquityAccount.getChartOfAccount().getCode()
            )
            || !openingEquityAccount.getChartOfAccount().isSystem()) {

            throw new BusinessException(
                HttpStatus.CONFLICT,
                "OPENING_EQUITY_CHART_OF_ACCOUNT_UNAVAILABLE",
                "期初權益帳戶未關聯有效的系統期初權益科目"
            );
        }

        User user = userRepository.getReferenceById(userId);

        JournalEntry journalEntry = buildOpeningBalanceJournal(
            user, account, request, definitions, LocalDateTime.now()
        );

        List<TransactionEntry> entries = buildOpeningBalanceEntries(
            journalEntry,
            account,
            openingEquityAccount,
            definitions.transactionType(),
            amount
        );

        entryBalanceValidator.validateTransactionEntries(entries);

        journalEntryRepository.save(journalEntry);
        transactionEntryRepository.saveAll(entries);

        // 第一版：一般資產與負債都用正數表示各自正常方向的餘額。
        account.setCurrentBalance(amount);

        // 期初權益的正常方向是貸方，餘額變動 = 貸方 − 借方。
        TransactionEntry equityEntry = entries.get(1);
        BigDecimal equityBalanceChange =
            equityEntry.getCreditAmount().subtract(equityEntry.getDebitAmount());

        openingEquityAccount.setCurrentBalance(
            openingEquityAccount.getCurrentBalance().add(equityBalanceChange)
        );

        accountOpeningBalanceRepository.save(
            new AccountOpeningBalance(account, journalEntry)
        );
    }

    @Transactional(readOnly = true)
    public AccountOpeningBalanceResponse getOpeningBalance(
        Long userId,
        Long workspaceId,
        Long ledgerId,
        Long accountId
    ) {
        if (!userRepository.existsByIdAndActiveTrueAndDeletedDateIsNullAndAccountStatus_Code(
            userId, "ACTIVE"
        )) {
            throw new BusinessException(
                HttpStatus.FORBIDDEN, "ACCOUNT_NOT_ACTIVE", "帳號目前無法查看期初入帳紀錄"
            );
        }

        workspaceAuthorizationService.requirePermission(
            workspaceId, userId, "ACCOUNT_BALANCE_READ"
        );

        var ledger = ledgerRepository
            .findByIdAndWorkspace_IdAndArchivedFalseAndDeletedDateIsNull(ledgerId, workspaceId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "LEDGER_NOT_FOUND", "找不到帳本"
            ));

        Account account = accountRepository
            .findByIdAndLedger_IdAndDeletedDateIsNull(accountId, ledger.getId())
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "找不到帳戶"
            ));

        var accountOpeningBalance = accountOpeningBalanceRepository.findById(account.getId())
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND,
                "OPENING_BALANCE_NOT_FOUND",
                "此帳戶尚無期初入帳紀錄"
            ));

        JournalEntry journalEntry = accountOpeningBalance.getJournalEntry();

        if (journalEntry.getPostedDate() == null || journalEntry.getDeletedDate() != null) {
            throw new IllegalStateException("期初登記指向未入帳或已刪除的傳票：" + journalEntry.getId());
        }

        List<TransactionEntry> entries = transactionEntryRepository
            .findAllByJournalEntry_IdAndAccount_IdAndDeletedDateIsNull(
                journalEntry.getId(), account.getId()
            );

        if (entries.size() != 1 || !entries.getFirst().hasValidEntrySide()) {
            throw new IllegalStateException("期初傳票缺少唯一且有效的目標帳戶分錄：" + account.getId());
        }

        return new AccountOpeningBalanceResponse(
            account.getId(),
            journalEntry.getId(),
            entries.getFirst().getAmount(),
            CurrencySummaryResponse.from(journalEntry.getCurrency()),
            journalEntry.getTransactionDate().toLocalDate()
        );
    }

    List<TransactionEntry> buildOpeningBalanceEntries(
        JournalEntry journalEntry,
        Account account,
        Account openingEquityAccount,
        TransactionType transactionType,
        BigDecimal amount
    ) {
        String accountClassCode =
            account.getAccountType().getAccountClass().getCode();

        boolean debitAccount = "ASSET".equals(accountClassCode);

        BigDecimal debitAmount = debitAccount ? amount : BigDecimal.ZERO;
        BigDecimal creditAmount = debitAccount ? BigDecimal.ZERO : amount;

        return List.of(
            new TransactionEntry(
                journalEntry,
                1,
                account,
                account.getChartOfAccount(),
                transactionType,
                debitAmount,
                creditAmount
            ),
            new TransactionEntry(
                journalEntry,
                2,
                openingEquityAccount,
                openingEquityAccount.getChartOfAccount(),
                transactionType,
                creditAmount,
                debitAmount
            )
        );
    }

    private OpeningBalancePostingDefinitions 
        requirePostingDefinitions(Long ledgerTypeId) {
            var sources = transactionSourceRepository
                .findAllByTransactionSourceType_CodeAndTransactionSourceType_ActiveTrueAndTransactionSourceType_DeletedDateIsNullAndSourceTypeIsNullAndSourceIdIsNullAndActiveTrueAndDeletedDateIsNull(
                    "MANUAL"
                );

            if (sources.size() != 1) {
                throw new BusinessException(
                    HttpStatus.CONFLICT,
                    "OPENING_BALANCE_SOURCE_UNAVAILABLE",
                    "期初入帳需要且只能有一筆有效的通用手動交易來源"
                );
            }

            TransactionStatus transactionStatus = transactionStatusRepository
                .findByCodeAndActiveTrueAndDeletedDateIsNull("POSTED")
                .orElseThrow(() -> new BusinessException(
                    HttpStatus.CONFLICT,
                    "OPENING_BALANCE_STATUS_UNAVAILABLE",
                    "找不到有效的已入帳狀態"
                ));

            TransactionType transactionType = transactionTypeRepository
                .findByLedgerType_IdAndCodeAndActiveTrueAndDeletedDateIsNull(
                    ledgerTypeId, "OPENING_BALANCE"
                )
                .orElseThrow(() -> new BusinessException(
                    HttpStatus.CONFLICT,
                    "OPENING_BALANCE_TRANSACTION_TYPE_UNAVAILABLE",
                    "此帳本類型尚未配置有效的期初入帳交易類型"
                ));

            return new OpeningBalancePostingDefinitions(
                sources.getFirst(), transactionStatus, transactionType
            );
        }

    private JournalEntry buildOpeningBalanceJournal(
        User user,
        Account account,
        PostAccountOpeningBalanceRequest request,
        OpeningBalancePostingDefinitions definitions,
        LocalDateTime postedDate
    ) {
        JournalEntry journalEntry = new JournalEntry(
            user,
            definitions.transactionSource(),
            definitions.transactionStatus(),
            account.getCurrency(),
            "OB-" + account.getId(),
            request.openingDate().atStartOfDay()
        );

        journalEntry.setPostedDate(postedDate);
        journalEntry.setNote("期初餘額入帳");

        return journalEntry;
    }
    
    private record OpeningBalancePostingDefinitions(
        TransactionSource transactionSource,
        TransactionStatus transactionStatus,
        TransactionType transactionType
    ) {}

    private void validateAccountChartOfAccount(
        Account account,
        Long workspaceId
    ) {
        var chartOfAccount = account.getChartOfAccount();
        var accountClass = chartOfAccount.getAccountClass();

        if (!chartOfAccount.isAvailable()
            || !chartOfAccount.getWorkspace().getId().equals(workspaceId)
            || !accountClass.getId()
                .equals(account.getAccountType().getAccountClass().getId())
            || !accountClass.isActive()
            || accountClass.getDeletedDate() != null) {

            throw new BusinessException(
                HttpStatus.CONFLICT,
                "CHART_OF_ACCOUNT_UNAVAILABLE",
                "帳戶關聯的會計科目目前不可用，無法執行期初入帳"
            );
        }
    }
}
