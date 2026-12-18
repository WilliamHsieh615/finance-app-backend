package com.williamhsieh.financeapp.reference.currency.dto.response;

import java.math.BigDecimal;

import com.williamhsieh.financeapp.reference.currency.entity.Currency;

public record CurrencySummaryResponse(
    Long id,
    String code,
    String name,
    String symbol,
    BigDecimal decimalPlaces
) {

    public static CurrencySummaryResponse from(
        Currency currency
    ) {
        return new CurrencySummaryResponse(
            currency.getId(),
            currency.getCode(),
            currency.getName(),
            currency.getSymbol(),
            currency.getDecimalPlaces()
        );
    }
}
