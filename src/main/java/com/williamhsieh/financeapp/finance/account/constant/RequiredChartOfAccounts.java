package com.williamhsieh.financeapp.finance.account.constant;

import java.util.Map;

public final class RequiredChartOfAccounts {

    private RequiredChartOfAccounts() {
    }

    public static final Map<String, String> REQUIRED_ACCOUNT_CLASSES =
        Map.of(
            "CASH_ON_HAND", "ASSET",
            "BANK_DEPOSITS", "ASSET",
            "E_WALLET_BALANCE", "ASSET",
            "CREDIT_CARD_PAYABLE", "LIABILITY",
            "OPENING_BALANCE_EQUITY", "EQUITY",
            "GENERAL_INCOME", "INCOME",
            "GENERAL_EXPENSE", "EXPENSE"
        );
}
