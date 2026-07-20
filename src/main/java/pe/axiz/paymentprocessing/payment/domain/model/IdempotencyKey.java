package pe.axiz.paymentprocessing.payment.domain.model;

import java.util.Objects;
import java.util.regex.Pattern;

import org.jmolecules.ddd.types.ValueObject;

public record IdempotencyKey(String value) implements ValueObject {

    private static final Pattern FORMAT = Pattern.compile("[A-Za-z0-9._:-]{8,80}");

    public IdempotencyKey {
        Objects.requireNonNull(value, "Idempotency-Key no puede ser nulo");
        if (!FORMAT.matcher(value).matches()) {
            throw new IllegalArgumentException(
                    "Idempotency-Key debe tener entre 8 y 80 caracteres alfanuméricos o . _ : -");
        }
    }
}
