package com.example.courier.payment;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.Currency;

/** {@code currency} is an optional ISO 4217 code and defaults to {@value #DEFAULT_CURRENCY}. */
public record PaymentRequest(
        @NotNull Long shipmentId,
        @NotNull @DecimalMin("0.01") @Digits(integer = 10, fraction = 2) BigDecimal amount,
        String currency) {

    public static final String DEFAULT_CURRENCY = "EUR";

    @JsonIgnore
    @AssertTrue(message = "must be a valid ISO 4217 currency code such as EUR or USD")
    public boolean isCurrencyValid() {
        if (currency == null) {
            return true;
        }
        try {
            return currency.length() == 3 && currency.equals(currency.toUpperCase())
                    && Currency.getInstance(currency) != null;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public String currencyOrDefault() {
        return currency == null ? DEFAULT_CURRENCY : currency;
    }
}
