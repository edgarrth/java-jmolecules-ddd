package pe.axiz.paymentprocessing.payment.application.usecase;

import java.math.BigDecimal;
import java.util.Objects;

import pe.axiz.paymentprocessing.payment.domain.model.IdempotencyKey;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentId;

public record CapturePaymentCommand(PaymentId paymentId, IdempotencyKey idempotencyKey, BigDecimal amount) {
    public CapturePaymentCommand {
        Objects.requireNonNull(paymentId);
        Objects.requireNonNull(idempotencyKey);
        Objects.requireNonNull(amount);
    }
}
