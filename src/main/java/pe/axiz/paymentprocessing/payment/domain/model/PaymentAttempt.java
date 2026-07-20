package pe.axiz.paymentprocessing.payment.domain.model;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.Identity;
import org.jmolecules.ddd.types.Entity;

public final class PaymentAttempt implements Entity<Payment, PaymentAttemptId> {

    @Identity
    private final PaymentAttemptId id;
    private final IdempotencyKey idempotencyKey;
    private final AttemptType type;
    private final AttemptOutcome outcome;
    private final Money amount;
    private final String gatewayReference;
    private final DeclineReason declineReason;
    private final Instant occurredAt;

    public PaymentAttempt(
            PaymentAttemptId id,
            IdempotencyKey idempotencyKey,
            AttemptType type,
            AttemptOutcome outcome,
            Money amount,
            String gatewayReference,
            DeclineReason declineReason,
            Instant occurredAt) {
        this.id = Objects.requireNonNull(id);
        this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
        this.type = Objects.requireNonNull(type);
        this.outcome = Objects.requireNonNull(outcome);
        this.amount = Objects.requireNonNull(amount);
        this.gatewayReference = requireText(gatewayReference, "gatewayReference");
        this.declineReason = declineReason;
        this.occurredAt = Objects.requireNonNull(occurredAt);
    }

    @Override
    public PaymentAttemptId getId() {
        return id;
    }

    public IdempotencyKey idempotencyKey() {
        return idempotencyKey;
    }

    public AttemptType type() {
        return type;
    }

    public AttemptOutcome outcome() {
        return outcome;
    }

    public Money amount() {
        return amount;
    }

    public String gatewayReference() {
        return gatewayReference;
    }

    public Optional<DeclineReason> declineReason() {
        return Optional.ofNullable(declineReason);
    }

    public Instant occurredAt() {
        return occurredAt;
    }

    private static String requireText(String value, String field) {
        Objects.requireNonNull(value, field + " no puede ser nulo");
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " no puede estar vacío");
        }
        return value;
    }
}
