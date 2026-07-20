package pe.axiz.paymentprocessing.payment.domain.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.jmolecules.event.types.DomainEvent;

@org.jmolecules.event.annotation.DomainEvent(
        namespace = "pe.axiz.paymentprocessing.payment",
        name = "payment-captured")
public record PaymentCapturedEvent(
        UUID paymentId,
        BigDecimal capturedAmount,
        BigDecimal totalCapturedAmount,
        String currency,
        boolean fullyCaptured,
        Instant occurredAt) implements DomainEvent {
}
