package pe.axiz.paymentprocessing.payment.domain.model;

import java.util.Objects;

import org.jmolecules.ddd.types.ValueObject;

public record AuthorizationCode(String value) implements ValueObject {

    public AuthorizationCode {
        Objects.requireNonNull(value, "El código de autorización no puede ser nulo");
        if (value.isBlank() || value.length() > 32) {
            throw new IllegalArgumentException("Código de autorización inválido");
        }
    }
}
