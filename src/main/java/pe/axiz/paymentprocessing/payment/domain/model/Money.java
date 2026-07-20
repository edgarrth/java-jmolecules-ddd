package pe.axiz.paymentprocessing.payment.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

import org.jmolecules.ddd.types.ValueObject;

public record Money(BigDecimal amount, CurrencyCode currency) implements ValueObject {

    private static final int SCALE = 2;

    public Money {
        Objects.requireNonNull(amount, "El monto no puede ser nulo");
        Objects.requireNonNull(currency, "La moneda no puede ser nula");
        amount = amount.setScale(SCALE, RoundingMode.UNNECESSARY);
        if (amount.signum() < 0) {
            throw new IllegalArgumentException("El monto no puede ser negativo");
        }
    }

    public static Money zero(CurrencyCode currency) {
        return new Money(BigDecimal.ZERO.setScale(SCALE), currency);
    }

    public Money add(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isPositive() {
        return amount.signum() > 0;
    }

    public boolean isGreaterThan(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount) > 0;
    }

    public boolean isLessThan(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount) < 0;
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "El monto comparado no puede ser nulo");
        if (currency != other.currency) {
            throw new IllegalArgumentException("Las monedas deben coincidir");
        }
    }
}
