package pe.axiz.paymentprocessing.payment.domain.model;

import java.util.Objects;
import java.util.UUID;

import org.jmolecules.ddd.types.Identifier;

public record PaymentId(UUID value) implements Identifier {

    public PaymentId {
        Objects.requireNonNull(value, "PaymentId no puede ser nulo");
    }

    public static PaymentId newId() {
        return new PaymentId(UUID.randomUUID());
    }
}
