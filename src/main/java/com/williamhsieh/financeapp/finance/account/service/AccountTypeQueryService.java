package com.williamhsieh.financeapp.finance.account.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.account.dto.response.AccountTypeOptionResponse;
import com.williamhsieh.financeapp.finance.account.repository.AccountTypeRepository;
import com.williamhsieh.financeapp.finance.ledger.dto.response.LedgerResponse;
import com.williamhsieh.financeapp.finance.ledger.service.LedgerService;

@Service
public class AccountTypeQueryService {

    private final LedgerService ledgerService;
    private final AccountTypeRepository accountTypeRepository;

    public AccountTypeQueryService(
        LedgerService ledgerService,
        AccountTypeRepository accountTypeRepository
    ) {
        this.ledgerService = ledgerService;
        this.accountTypeRepository = accountTypeRepository;
    }

    @Transactional(readOnly = true)
    public List<AccountTypeOptionResponse> getAccountTypeOptions(
        Long userId,
        Long workspaceId,
        Long ledgerId
    ) {
        LedgerResponse ledger =
            ledgerService.getWorkspaceLedger(userId, workspaceId, ledgerId);

        return accountTypeRepository
            .findAllByLedgerType_IdAndActiveTrueAndDeletedDateIsNullOrderByCodeAsc(
                ledger.ledgerType().id()
            )
            .stream()
            .filter(accountType -> accountType.isUserCreatable())
            .map(AccountTypeOptionResponse::from)
            .toList();
    }
}
