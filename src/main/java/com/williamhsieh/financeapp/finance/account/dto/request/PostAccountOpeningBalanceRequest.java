package com.williamhsieh.financeapp.finance.account.dto.request;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Positive;

public record PostAccountOpeningBalanceRequest(
    @NotNull(message = "期初金額不可為空")
    @Positive(message = "期初金額必須大於 0")
    @Digits(integer = 10, fraction = 8,
            message = "期初金額最多可有 10 位整數與 8 位小數")
    BigDecimal amount,

    @NotNull(message = "期初日期不可為空")
    @PastOrPresent(message = "期初日期不可晚於今天")
    LocalDate openingDate
) {}
