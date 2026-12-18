package com.williamhsieh.financeapp.finance.account.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.williamhsieh.financeapp.reference.currency.dto.response.CurrencySummaryResponse;

public record AccountOpeningBalanceResponse(
    Long accountId,
    Long journalEntryId,
    BigDecimal amount,
    CurrencySummaryResponse currency,
    LocalDate openingDate
) {}
