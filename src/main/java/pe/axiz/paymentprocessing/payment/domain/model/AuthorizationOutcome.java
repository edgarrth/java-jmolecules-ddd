package pe.axiz.paymentprocessing.payment.domain.model;

import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.types.ValueObject;

public record AuthorizationOutcome(
        boolean approved,
        AuthorizationCode authorizationCode,
        DeclineReason declineReason,
        String gatewayReference) implements ValueObject {

    public AuthorizationOutcome {
        Objects.requireNonNull(gatewayReference, "La referencia del gateway no puede ser nula");
        if (gatewayReference.isBlank()) {
            throw new IllegalArgumentException("La referencia del gateway no puede estar vacía");
        }
        if (approved && authorizationCode == null) {
            throw new IllegalArgumentException("Una autorización aprobada requiere código de autorización");
        }
        if (!approved && declineReason == null) {
            throw new IllegalArgumentException("Una autorización rechazada requiere motivo");
        }
    }

    public static AuthorizationOutcome approved(AuthorizationCode code, String gatewayReference) {
        return new AuthorizationOutcome(true, code, null, gatewayReference);
    }

    public static AuthorizationOutcome declined(DeclineReason reason, String gatewayReference) {
        return new AuthorizationOutcome(false, null, reason, gatewayReference);
    }

    public Optional<AuthorizationCode> authorizationCodeOptional() {
        return Optional.ofNullable(authorizationCode);
    }

    public Optional<DeclineReason> declineReasonOptional() {
        return Optional.ofNullable(declineReason);
    }
}
