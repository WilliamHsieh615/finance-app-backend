package com.williamhsieh.financeapp.finance.ledger.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.williamhsieh.financeapp.finance.ledger.dto.response.LedgerTypeOptionResponse;
import com.williamhsieh.financeapp.finance.ledger.repository.LedgerTypeRepository;

@Service
public class LedgerTypeQueryService {

    private final LedgerTypeRepository
        ledgerTypeRepository;

    public LedgerTypeQueryService(
        LedgerTypeRepository ledgerTypeRepository
    ) {
        this.ledgerTypeRepository =
            ledgerTypeRepository;
    }

    @Transactional(readOnly = true)
    public List<LedgerTypeOptionResponse>
        getActiveLedgerTypes() {

        return ledgerTypeRepository
            .findAllByActiveTrueAndDeletedDateIsNullOrderByCodeAsc()
            .stream()
            .map(LedgerTypeOptionResponse::from)
            .toList();
    }
}
