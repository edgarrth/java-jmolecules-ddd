package pe.axiz.paymentprocessing.payment.domain.service;

import java.time.Instant;

import org.jmolecules.ddd.annotation.Factory;

import pe.axiz.paymentprocessing.payment.domain.model.IdempotencyKey;
import pe.axiz.paymentprocessing.payment.domain.model.MerchantId;
import pe.axiz.paymentprocessing.payment.domain.model.Money;
import pe.axiz.paymentprocessing.payment.domain.model.Payment;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentId;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentMethod;

@Factory
public class PaymentFactory {

    public Payment createAuthorization(
            MerchantId merchantId,
            IdempotencyKey idempotencyKey,
            Money amount,
            PaymentMethod paymentMethod,
            Instant createdAt) {
        return new Payment(PaymentId.newId(), merchantId, idempotencyKey, amount, paymentMethod, createdAt);
    }
}
