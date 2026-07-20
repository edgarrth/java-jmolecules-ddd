package pe.axiz.paymentprocessing.payment.domain.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.jmolecules.event.types.DomainEvent;

@org.jmolecules.event.annotation.DomainEvent(
        namespace = "pe.axiz.paymentprocessing.payment",
        name = "payment-declined")
public record PaymentDeclinedEvent(
        UUID paymentId,
        UUID merchantId,
        BigDecimal amount,
        String currency,
        String reasonCode,
        Instant occurredAt) implements DomainEvent {
}
