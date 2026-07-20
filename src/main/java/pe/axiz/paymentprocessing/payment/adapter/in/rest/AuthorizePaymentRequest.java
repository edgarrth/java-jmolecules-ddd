package pe.axiz.paymentprocessing.payment.adapter.in.rest;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import pe.axiz.paymentprocessing.payment.domain.model.CurrencyCode;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentMethodType;

public record AuthorizePaymentRequest(
        @NotNull UUID merchantId,
        @NotNull @DecimalMin(value = "0.01") @Digits(integer = 12, fraction = 2) BigDecimal amount,
        @NotNull CurrencyCode currency,
        @NotNull @Valid PaymentMethodRequest paymentMethod) {

    public record PaymentMethodRequest(
            @NotNull PaymentMethodType type,
            @NotBlank @Size(max = 128) @Pattern(regexp = "tok_[A-Za-z0-9_-]{4,120}") String token,
            @NotBlank @Pattern(regexp = "\\d{4}") String last4) {
    }
}
