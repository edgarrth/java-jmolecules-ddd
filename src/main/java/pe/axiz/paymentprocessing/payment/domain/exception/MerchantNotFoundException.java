package pe.axiz.paymentprocessing.payment.domain.exception;

import pe.axiz.paymentprocessing.payment.domain.model.MerchantId;

public class MerchantNotFoundException extends RuntimeException {

    public MerchantNotFoundException(MerchantId merchantId) {
        super("No existe el comercio " + merchantId.value());
    }
}
