package pe.axiz.paymentprocessing.payment.domain.model;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.jmolecules.ddd.annotation.Identity;
import org.jmolecules.ddd.types.AggregateRoot;
import org.jmolecules.event.types.DomainEvent;

import pe.axiz.paymentprocessing.payment.domain.event.PaymentAuthorizedEvent;
import pe.axiz.paymentprocessing.payment.domain.event.PaymentCapturedEvent;
import pe.axiz.paymentprocessing.payment.domain.event.PaymentDeclinedEvent;
import pe.axiz.paymentprocessing.payment.domain.exception.DomainRuleViolationException;

public final class Payment implements AggregateRoot<Payment, PaymentId> {

    @Identity
    private final PaymentId id;
    private final MerchantId merchantId;
    private final IdempotencyKey authorizationIdempotencyKey;
    private final Money authorizedAmount;
    private Money capturedAmount;
    private final PaymentMethod paymentMethod;
    private PaymentStatus status;
    private AuthorizationCode authorizationCode;
    private DeclineReason declineReason;
    private final Instant createdAt;
    private Instant updatedAt;
    private final Long version;
    private final List<PaymentAttempt> attempts;
    private final List<DomainEvent> domainEvents = new ArrayList<>();

    public Payment(
            PaymentId id,
            MerchantId merchantId,
            IdempotencyKey authorizationIdempotencyKey,
            Money authorizedAmount,
            PaymentMethod paymentMethod,
            Instant createdAt) {
        this(id, merchantId, authorizationIdempotencyKey, authorizedAmount, Money.zero(authorizedAmount.currency()),
                paymentMethod, PaymentStatus.CREATED, null, null, createdAt, createdAt, null, List.of());
    }

    public Payment(
            PaymentId id,
            MerchantId merchantId,
            IdempotencyKey authorizationIdempotencyKey,
            Money authorizedAmount,
            Money capturedAmount,
            PaymentMethod paymentMethod,
            PaymentStatus status,
            AuthorizationCode authorizationCode,
            DeclineReason declineReason,
            Instant createdAt,
            Instant updatedAt,
            Long version,
            List<PaymentAttempt> attempts) {
        this.id = Objects.requireNonNull(id);
        this.merchantId = Objects.requireNonNull(merchantId);
        this.authorizationIdempotencyKey = Objects.requireNonNull(authorizationIdempotencyKey);
        this.authorizedAmount = Objects.requireNonNull(authorizedAmount);
        this.capturedAmount = Objects.requireNonNull(capturedAmount);
        this.paymentMethod = Objects.requireNonNull(paymentMethod);
        this.status = Objects.requireNonNull(status);
        this.authorizationCode = authorizationCode;
        this.declineReason = declineReason;
        this.createdAt = Objects.requireNonNull(createdAt);
        this.updatedAt = Objects.requireNonNull(updatedAt);
        this.version = version;
        this.attempts = new ArrayList<>(Objects.requireNonNull(attempts));
        validateRehydratedState();
    }

    public boolean matchesAuthorizationRequest(Money amount, PaymentMethod method) {
        return authorizedAmount.equals(amount) && paymentMethod.equals(method);
    }

    public Optional<PaymentAttempt> captureAttempt(IdempotencyKey key) {
        Objects.requireNonNull(key);
        return attempts.stream()
                .filter(attempt -> attempt.type() == AttemptType.CAPTURE)
                .filter(attempt -> attempt.idempotencyKey().equals(key))
                .findFirst();
    }

    public void recordAuthorization(AuthorizationOutcome outcome, Instant occurredAt) {
        Objects.requireNonNull(outcome);
        Objects.requireNonNull(occurredAt);
        if (status != PaymentStatus.CREATED) {
            throw new DomainRuleViolationException("PAYMENT_ALREADY_PROCESSED",
                    "El pago ya tiene un resultado de autorización");
        }

        if (outcome.approved()) {
            authorizationCode = outcome.authorizationCode();
            status = PaymentStatus.AUTHORIZED;
            attempts.add(new PaymentAttempt(PaymentAttemptId.newId(), authorizationIdempotencyKey,
                    AttemptType.AUTHORIZATION, AttemptOutcome.APPROVED, authorizedAmount,
                    outcome.gatewayReference(), null, occurredAt));
            domainEvents.add(new PaymentAuthorizedEvent(id.value(), merchantId.value(), authorizedAmount.amount(),
                    authorizedAmount.currency().name(), occurredAt));
        } else {
            declineReason = outcome.declineReason();
            status = PaymentStatus.DECLINED;
            attempts.add(new PaymentAttempt(PaymentAttemptId.newId(), authorizationIdempotencyKey,
                    AttemptType.AUTHORIZATION, AttemptOutcome.DECLINED, authorizedAmount,
                    outcome.gatewayReference(), declineReason, occurredAt));
            domainEvents.add(new PaymentDeclinedEvent(id.value(), merchantId.value(), authorizedAmount.amount(),
                    authorizedAmount.currency().name(), declineReason.code(), occurredAt));
        }
        updatedAt = occurredAt;
    }

    public void validateCapture(Money amount) {
        Objects.requireNonNull(amount);
        if (status != PaymentStatus.AUTHORIZED && status != PaymentStatus.PARTIALLY_CAPTURED) {
            throw new DomainRuleViolationException("PAYMENT_NOT_CAPTURABLE",
                    "Solo se puede capturar un pago autorizado o parcialmente capturado");
        }
        if (!amount.isPositive()) {
            throw new DomainRuleViolationException("CAPTURE_AMOUNT_INVALID",
                    "El monto de captura debe ser mayor que cero");
        }
        if (capturedAmount.add(amount).isGreaterThan(authorizedAmount)) {
            throw new DomainRuleViolationException("CAPTURE_EXCEEDS_AUTHORIZATION",
                    "La captura acumulada no puede exceder el monto autorizado");
        }
    }

    public void recordCapture(
            IdempotencyKey idempotencyKey,
            Money amount,
            CaptureOutcome outcome,
            Instant occurredAt) {
        Objects.requireNonNull(idempotencyKey);
        Objects.requireNonNull(outcome);
        Objects.requireNonNull(occurredAt);
        validateCapture(amount);

        if (captureAttempt(idempotencyKey).isPresent()) {
            throw new DomainRuleViolationException("CAPTURE_ALREADY_PROCESSED",
                    "La captura ya fue procesada con la misma Idempotency-Key");
        }

        if (!outcome.approved()) {
            attempts.add(new PaymentAttempt(PaymentAttemptId.newId(), idempotencyKey, AttemptType.CAPTURE,
                    AttemptOutcome.DECLINED, amount, outcome.gatewayReference(), outcome.declineReason(), occurredAt));
            updatedAt = occurredAt;
            return;
        }

        capturedAmount = capturedAmount.add(amount);
        status = capturedAmount.isLessThan(authorizedAmount)
                ? PaymentStatus.PARTIALLY_CAPTURED
                : PaymentStatus.CAPTURED;
        attempts.add(new PaymentAttempt(PaymentAttemptId.newId(), idempotencyKey, AttemptType.CAPTURE,
                AttemptOutcome.APPROVED, amount, outcome.gatewayReference(), null, occurredAt));
        domainEvents.add(new PaymentCapturedEvent(id.value(), amount.amount(), capturedAmount.amount(),
                amount.currency().name(), status == PaymentStatus.CAPTURED, occurredAt));
        updatedAt = occurredAt;
    }

    public List<DomainEvent> pullDomainEvents() {
        List<DomainEvent> events = List.copyOf(domainEvents);
        domainEvents.clear();
        return events;
    }

    @Override
    public PaymentId getId() {
        return id;
    }

    public MerchantId merchantId() {
        return merchantId;
    }

    public IdempotencyKey authorizationIdempotencyKey() {
        return authorizationIdempotencyKey;
    }

    public Money authorizedAmount() {
        return authorizedAmount;
    }

    public Money capturedAmount() {
        return capturedAmount;
    }

    public PaymentMethod paymentMethod() {
        return paymentMethod;
    }

    public PaymentStatus status() {
        return status;
    }

    public Optional<AuthorizationCode> authorizationCode() {
        return Optional.ofNullable(authorizationCode);
    }

    public Optional<DeclineReason> declineReason() {
        return Optional.ofNullable(declineReason);
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public Long version() {
        return version;
    }

    public List<PaymentAttempt> attempts() {
        return Collections.unmodifiableList(attempts);
    }

    private void validateRehydratedState() {
        if (capturedAmount.isGreaterThan(authorizedAmount)) {
            throw new IllegalArgumentException("El monto capturado no puede exceder el monto autorizado");
        }
        if (status == PaymentStatus.CAPTURED && capturedAmount.isLessThan(authorizedAmount)) {
            throw new IllegalArgumentException("Un pago CAPTURED debe tener el monto total capturado");
        }
    }
}
