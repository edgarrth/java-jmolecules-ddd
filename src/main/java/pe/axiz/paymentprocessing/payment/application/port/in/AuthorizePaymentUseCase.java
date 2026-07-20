package pe.axiz.paymentprocessing.payment.application.port.in;

import org.jmolecules.architecture.hexagonal.PrimaryPort;

import pe.axiz.paymentprocessing.payment.application.usecase.AuthorizePaymentCommand;
import pe.axiz.paymentprocessing.payment.application.usecase.PaymentResult;

@PrimaryPort(name = "AuthorizePayment", description = "Autoriza un pago tokenizado de forma idempotente.")
public interface AuthorizePaymentUseCase {
    PaymentResult authorize(AuthorizePaymentCommand command);
}
