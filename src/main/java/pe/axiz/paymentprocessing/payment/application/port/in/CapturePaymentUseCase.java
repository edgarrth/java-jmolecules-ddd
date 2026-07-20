package pe.axiz.paymentprocessing.payment.application.port.in;

import org.jmolecules.architecture.hexagonal.PrimaryPort;

import pe.axiz.paymentprocessing.payment.application.usecase.CapturePaymentCommand;
import pe.axiz.paymentprocessing.payment.application.usecase.PaymentResult;

@PrimaryPort(name = "CapturePayment", description = "Captura parcial o totalmente un pago autorizado.")
public interface CapturePaymentUseCase {
    PaymentResult capture(CapturePaymentCommand command);
}
