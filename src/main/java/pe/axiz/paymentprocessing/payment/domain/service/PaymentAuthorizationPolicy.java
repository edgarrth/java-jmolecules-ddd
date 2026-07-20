package pe.axiz.paymentprocessing.payment.domain.service;

import org.jmolecules.ddd.annotation.Service;

import pe.axiz.paymentprocessing.payment.domain.exception.DomainRuleViolationException;
import pe.axiz.paymentprocessing.payment.domain.model.MerchantProfile;
import pe.axiz.paymentprocessing.payment.domain.model.Money;

@Service
public class PaymentAuthorizationPolicy {

    public void validate(MerchantProfile merchant, Money amount) {
        if (!merchant.active()) {
            throw new DomainRuleViolationException("MERCHANT_INACTIVE", "El comercio se encuentra inactivo");
        }
        if (!amount.isPositive()) {
            throw new DomainRuleViolationException("PAYMENT_AMOUNT_INVALID", "El monto debe ser mayor que cero");
        }
        if (amount.currency() != merchant.maximumTransactionAmount().currency()) {
            throw new DomainRuleViolationException("CURRENCY_NOT_SUPPORTED",
                    "La moneda no está habilitada para el comercio");
        }
        if (amount.isGreaterThan(merchant.maximumTransactionAmount())) {
            throw new DomainRuleViolationException("MERCHANT_LIMIT_EXCEEDED",
                    "El monto supera el máximo por transacción del comercio");
        }
    }
}
