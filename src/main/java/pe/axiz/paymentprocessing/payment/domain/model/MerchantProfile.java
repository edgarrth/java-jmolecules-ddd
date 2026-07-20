package pe.axiz.paymentprocessing.payment.domain.model;

import java.util.Objects;

import org.jmolecules.ddd.types.ValueObject;

public record MerchantProfile(
        MerchantId merchantId,
        String name,
        boolean active,
        Money maximumTransactionAmount) implements ValueObject {

    public MerchantProfile {
        Objects.requireNonNull(merchantId, "MerchantId no puede ser nulo");
        Objects.requireNonNull(name, "El nombre del comercio no puede ser nulo");
        Objects.requireNonNull(maximumTransactionAmount, "El máximo por transacción no puede ser nulo");
        if (name.isBlank()) {
            throw new IllegalArgumentException("El nombre del comercio no puede estar vacío");
        }
    }
}
