package pe.axiz.paymentprocessing.payment.domain.model;

import java.util.Objects;
import java.util.UUID;

import org.jmolecules.ddd.types.Identifier;

public record PaymentAttemptId(UUID value) implements Identifier {

    public PaymentAttemptId {
        Objects.requireNonNull(value, "PaymentAttemptId no puede ser nulo");
    }

    public static PaymentAttemptId newId() {
        return new PaymentAttemptId(UUID.randomUUID());
    }
}
