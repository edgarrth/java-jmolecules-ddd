package pe.axiz.paymentprocessing.payment.domain.model;

import java.util.Objects;

import org.jmolecules.ddd.types.ValueObject;

public record CaptureOutcome(boolean approved, DeclineReason declineReason, String gatewayReference)
        implements ValueObject {

    public CaptureOutcome {
        Objects.requireNonNull(gatewayReference, "La referencia del gateway no puede ser nula");
        if (gatewayReference.isBlank()) {
            throw new IllegalArgumentException("La referencia del gateway no puede estar vacía");
        }
        if (!approved && declineReason == null) {
            throw new IllegalArgumentException("Una captura rechazada requiere motivo");
        }
    }

    public static CaptureOutcome approved(String gatewayReference) {
        return new CaptureOutcome(true, null, gatewayReference);
    }

    public static CaptureOutcome declined(DeclineReason reason, String gatewayReference) {
        return new CaptureOutcome(false, reason, gatewayReference);
    }
}
