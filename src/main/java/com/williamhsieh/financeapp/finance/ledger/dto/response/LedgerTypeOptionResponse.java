package com.williamhsieh.financeapp.finance.ledger.dto.response;

import com.williamhsieh.financeapp.finance.ledger.entity.LedgerType;

public record LedgerTypeOptionResponse(
    Long id,
    String code,
    String name,
    String note
) {

    public static LedgerTypeOptionResponse from(
        LedgerType ledgerType
    ) {
        return new LedgerTypeOptionResponse(
            ledgerType.getId(),
            ledgerType.getCode(),
            ledgerType.getName(),
            ledgerType.getNote()
        );
    }
}
