package pe.axiz.paymentprocessing.payment.application.port.in;

import org.jmolecules.architecture.hexagonal.PrimaryPort;

import pe.axiz.paymentprocessing.payment.application.usecase.PaymentResult;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentId;

@PrimaryPort(name = "GetPayment", description = "Consulta el estado y detalle de un pago.")
public interface GetPaymentUseCase {
    PaymentResult get(PaymentId paymentId);
}
