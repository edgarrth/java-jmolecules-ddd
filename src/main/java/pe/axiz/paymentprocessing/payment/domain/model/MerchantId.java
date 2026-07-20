package pe.axiz.paymentprocessing.payment.domain.model;

import java.util.Objects;
import java.util.UUID;

import org.jmolecules.ddd.types.Identifier;

public record MerchantId(UUID value) implements Identifier {

    public MerchantId {
        Objects.requireNonNull(value, "MerchantId no puede ser nulo");
    }
}
