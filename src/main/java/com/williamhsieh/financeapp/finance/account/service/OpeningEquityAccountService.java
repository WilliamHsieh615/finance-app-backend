package com.williamhsieh.financeapp.finance.account.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.entity.Account;
import com.williamhsieh.financeapp.finance.account.repository.AccountRepository;
import com.williamhsieh.financeapp.finance.account.repository.AccountTypeRepository;
import com.williamhsieh.financeapp.finance.ledger.repository.LedgerRepository;
import com.williamhsieh.financeapp.reference.currency.repository.CurrencyRepository;
import com.williamhsieh.financeapp.shared.exception.BusinessException;
import com.williamhsieh.financeapp.finance.account.entity.ChartOfAccount;
import com.williamhsieh.financeapp.finance.account.repository.ChartOfAccountRepository;

@Service
public class OpeningEquityAccountService {

    private static final String OPENING_EQUITY_CODE = "OPENING_BALANCE_EQUITY";

    private final LedgerRepository ledgerRepository;
    private final AccountTypeRepository accountTypeRepository;
    private final AccountRepository accountRepository;
    private final CurrencyRepository currencyRepository;
    private final ChartOfAccountRepository chartOfAccountRepository;

    public OpeningEquityAccountService(
        LedgerRepository ledgerRepository,
        AccountTypeRepository accountTypeRepository,
        AccountRepository accountRepository,
        CurrencyRepository currencyRepository,
        ChartOfAccountRepository chartOfAccountRepository
    ) {
        this.ledgerRepository = ledgerRepository;
        this.accountTypeRepository = accountTypeRepository;
        this.accountRepository = accountRepository;
        this.currencyRepository = currencyRepository;
        this.chartOfAccountRepository = chartOfAccountRepository;
    }

    @Transactional
    public Account getOrCreateOpeningEquityAccount(
        Long workspaceId, Long ledgerId, Long currencyId
    ) {
        var ledger = ledgerRepository.findUnarchivedLedgerForUpdate(workspaceId, ledgerId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "LEDGER_NOT_FOUND", "找不到帳本"
            ));

        if (!ledger.isActive()) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "LEDGER_NOT_ACTIVE", "帳本已停用"
            );
        }

        var accountType = accountTypeRepository
            .findByLedgerType_IdAndCodeAndActiveTrueAndDeletedDateIsNull(
                ledger.getLedgerType().getId(), OPENING_EQUITY_CODE
            )
            .orElseThrow(() -> new BusinessException(
                HttpStatus.CONFLICT,
                "OPENING_EQUITY_TYPE_UNAVAILABLE",
                "此帳本類型未配置可用的期初權益類型"
            ));

        var currency = currencyRepository.findByIdAndDeletedDateIsNull(currencyId)
            .orElseThrow(() -> new BusinessException(
                HttpStatus.NOT_FOUND, "CURRENCY_NOT_FOUND", "找不到指定幣別"
            ));

        var matches = accountRepository.findAllByLedger_IdAndAccountType_IdAndCurrency_Id(
            ledger.getId(), accountType.getId(), currency.getId()
        );

        if (matches.size() > 1) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "OPENING_EQUITY_ACCOUNT_DUPLICATED", "期初權益帳戶有重複紀錄"
            );
        }

        if (!matches.isEmpty()) {
            Account account = matches.getFirst();

            if (!account.isActive() || account.getDeletedDate() != null) {
                throw new BusinessException(
                    HttpStatus.CONFLICT, "OPENING_EQUITY_ACCOUNT_UNAVAILABLE", "期初權益帳戶不可用"
                );
            }

            return account;
        }

        String name = "期初餘額權益 (" + currency.getCode() + ")";

        if (accountRepository.existsByLedger_IdAndNameIgnoreCase(ledger.getId(), name)) {
            throw new BusinessException(
                HttpStatus.CONFLICT, "OPENING_EQUITY_NAME_CONFLICT", "期初權益帳戶名稱已被占用"
            );
        }

        ChartOfAccount chartOfAccount = chartOfAccountRepository
            .findByWorkspace_IdAndCodeAndActiveTrueAndDeletedDateIsNull(
                workspaceId, OPENING_EQUITY_CODE
            )
            .filter(candidate -> candidate.getAccountClass().getId()
                .equals(accountType.getAccountClass().getId()))
            .orElseThrow(() -> new BusinessException(
                HttpStatus.CONFLICT,
                "OPENING_EQUITY_CHART_OF_ACCOUNT_UNAVAILABLE",
                "此工作區沒有可用且類別相符的期初權益科目"
            ));

        return accountRepository.save(
            new Account(ledger, accountType, chartOfAccount, currency, name)
        );
    }
}
