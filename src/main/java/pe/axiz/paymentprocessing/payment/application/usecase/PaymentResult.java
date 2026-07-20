package pe.axiz.paymentprocessing.payment.application.usecase;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record PaymentResult(
        UUID paymentId,
        UUID merchantId,
        String status,
        BigDecimal authorizedAmount,
        BigDecimal capturedAmount,
        String currency,
        String paymentMethodType,
        String maskedPaymentMethod,
        String authorizationCode,
        String declineCode,
        String declineMessage,
        Instant createdAt,
        Instant updatedAt,
        boolean idempotentReplay) {
}
