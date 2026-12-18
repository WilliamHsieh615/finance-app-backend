package com.williamhsieh.financeapp.finance.ledger.dto.response;

import java.time.LocalDateTime;

import com.williamhsieh.financeapp.finance.ledger.entity.Ledger;
import com.williamhsieh.financeapp.reference.currency.dto.response.CurrencySummaryResponse;

public record LedgerResponse(
    Long id,
    LedgerTypeOptionResponse ledgerType,
    CurrencySummaryResponse baseCurrency,
    String name,
    String note,
    boolean active,
    boolean archived,
    LocalDateTime archivedDate,
    LocalDateTime createdDate,
    LocalDateTime updatedDate
) {

    public static LedgerResponse from(
        Ledger ledger
    ) {
        return new LedgerResponse(
            ledger.getId(),
            LedgerTypeOptionResponse.from(
                ledger.getLedgerType()
            ),
            CurrencySummaryResponse.from(
                ledger.getBaseCurrency()
            ),
            ledger.getName(),
            ledger.getNote(),
            ledger.isActive(),
            ledger.isArchived(),
            ledger.getArchivedDate(),
            ledger.getCreatedDate(),
            ledger.getUpdatedDate()
        );
    }
}
