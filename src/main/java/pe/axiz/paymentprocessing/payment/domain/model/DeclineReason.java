package pe.axiz.paymentprocessing.payment.domain.model;

import java.util.Objects;

import org.jmolecules.ddd.types.ValueObject;

public record DeclineReason(String code, String message) implements ValueObject {

    public DeclineReason {
        Objects.requireNonNull(code, "El código de rechazo no puede ser nulo");
        Objects.requireNonNull(message, "El mensaje de rechazo no puede ser nulo");
        if (code.isBlank() || code.length() > 50 || message.isBlank() || message.length() > 200) {
            throw new IllegalArgumentException("Motivo de rechazo inválido");
        }
    }
}
