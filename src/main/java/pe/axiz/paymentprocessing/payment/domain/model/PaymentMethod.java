package pe.axiz.paymentprocessing.payment.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;

import org.jmolecules.ddd.types.ValueObject;

public record PaymentMethod(PaymentMethodType type, String token, String last4) implements ValueObject {

    private static final Pattern TOKEN_PATTERN = Pattern.compile("tok_[A-Za-z0-9_-]{4,120}");
    private static final Pattern LAST4_PATTERN = Pattern.compile("\\d{4}");

    public PaymentMethod {
        Objects.requireNonNull(type, "El tipo del medio de pago no puede ser nulo");
        Objects.requireNonNull(token, "El token no puede ser nulo");
        Objects.requireNonNull(last4, "last4 no puede ser nulo");
        if (!TOKEN_PATTERN.matcher(token).matches()) {
            throw new IllegalArgumentException("El token del medio de pago tiene un formato inválido");
        }
        if (!LAST4_PATTERN.matcher(last4).matches()) {
            throw new IllegalArgumentException("last4 debe contener exactamente cuatro dígitos");
        }
    }

    public String masked() {
        return "****" + last4;
    }
}
