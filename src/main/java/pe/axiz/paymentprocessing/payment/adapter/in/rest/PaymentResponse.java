package pe.axiz.paymentprocessing.payment.adapter.in.rest;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import pe.axiz.paymentprocessing.payment.application.usecase.PaymentResult;

public record PaymentResponse(
        UUID paymentId,
        UUID merchantId,
        String status,
        BigDecimal authorizedAmount,
        BigDecimal capturedAmount,
        String currency,
        String paymentMethodType,
        String maskedPaymentMethod,
        String authorizationCode,
        DeclineResponse decline,
        Instant createdAt,
        Instant updatedAt,
        boolean idempotentReplay) {

    public static PaymentResponse from(PaymentResult result) {
        DeclineResponse decline = result.declineCode() == null
                ? null
                : new DeclineResponse(result.declineCode(), result.declineMessage());
        return new PaymentResponse(result.paymentId(), result.merchantId(), result.status(),
                result.authorizedAmount(), result.capturedAmount(), result.currency(), result.paymentMethodType(),
                result.maskedPaymentMethod(), result.authorizationCode(), decline, result.createdAt(), result.updatedAt(),
                result.idempotentReplay());
    }

    public record DeclineResponse(String code, String message) {
    }
}
