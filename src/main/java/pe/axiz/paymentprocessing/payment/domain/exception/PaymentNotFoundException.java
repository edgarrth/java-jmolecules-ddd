package pe.axiz.paymentprocessing.payment.domain.exception;

import pe.axiz.paymentprocessing.payment.domain.model.PaymentId;

public class PaymentNotFoundException extends RuntimeException {

    public PaymentNotFoundException(PaymentId paymentId) {
        super("No existe el pago " + paymentId.value());
    }
}
