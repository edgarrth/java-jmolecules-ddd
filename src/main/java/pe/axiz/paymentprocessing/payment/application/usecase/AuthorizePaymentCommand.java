package pe.axiz.paymentprocessing.payment.application.usecase;

import java.util.Objects;

import pe.axiz.paymentprocessing.payment.domain.model.IdempotencyKey;
import pe.axiz.paymentprocessing.payment.domain.model.MerchantId;
import pe.axiz.paymentprocessing.payment.domain.model.Money;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentMethod;

public record AuthorizePaymentCommand(
        MerchantId merchantId,
        IdempotencyKey idempotencyKey,
        Money amount,
        PaymentMethod paymentMethod) {

    public AuthorizePaymentCommand {
        Objects.requireNonNull(merchantId);
        Objects.requireNonNull(idempotencyKey);
        Objects.requireNonNull(amount);
        Objects.requireNonNull(paymentMethod);
    }
}
