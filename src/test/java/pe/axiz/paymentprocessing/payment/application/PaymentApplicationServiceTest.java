package pe.axiz.paymentprocessing.payment.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.jmolecules.event.types.DomainEvent;
import org.junit.jupiter.api.Test;

import pe.axiz.paymentprocessing.payment.application.exception.IdempotencyConflictException;
import pe.axiz.paymentprocessing.payment.application.port.out.DomainEventPublisherPort;
import pe.axiz.paymentprocessing.payment.application.port.out.MerchantProfilePort;
import pe.axiz.paymentprocessing.payment.application.port.out.PaymentGatewayPort;
import pe.axiz.paymentprocessing.payment.application.port.out.PaymentRepositoryPort;
import pe.axiz.paymentprocessing.payment.application.usecase.AuthorizePaymentCommand;
import pe.axiz.paymentprocessing.payment.application.usecase.CapturePaymentCommand;
import pe.axiz.paymentprocessing.payment.domain.model.AuthorizationCode;
import pe.axiz.paymentprocessing.payment.domain.model.AuthorizationOutcome;
import pe.axiz.paymentprocessing.payment.domain.model.CaptureOutcome;
import pe.axiz.paymentprocessing.payment.domain.model.CurrencyCode;
import pe.axiz.paymentprocessing.payment.domain.model.IdempotencyKey;
import pe.axiz.paymentprocessing.payment.domain.model.MerchantId;
import pe.axiz.paymentprocessing.payment.domain.model.MerchantProfile;
import pe.axiz.paymentprocessing.payment.domain.model.Money;
import pe.axiz.paymentprocessing.payment.domain.model.Payment;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentId;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentMethod;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentMethodType;
import pe.axiz.paymentprocessing.payment.domain.service.PaymentAuthorizationPolicy;
import pe.axiz.paymentprocessing.payment.domain.service.PaymentFactory;

class PaymentApplicationServiceTest {

    private static final MerchantId MERCHANT_ID =
            new MerchantId(UUID.fromString("11111111-1111-1111-1111-111111111111"));
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-07-18T12:00:00Z"), ZoneOffset.UTC);

    @Test
    void shouldReturnSamePaymentWithoutCallingGatewayAgainForSameAuthorizationKey() {
        var repository = new InMemoryPaymentRepository();
        var events = new CollectingEventPublisher();
        var gateway = new CountingGateway();
        var service = service(repository, gateway, events);
        var command = authorization("order-12345678", "25.00");

        var first = service.authorize(command);
        var replay = service.authorize(command);

        assertThat(replay.paymentId()).isEqualTo(first.paymentId());
        assertThat(replay.idempotentReplay()).isTrue();
        assertThat(repository.payments).hasSize(1);
        assertThat(gateway.authorizationCalls).hasValue(1);
        assertThat(events.events).hasSize(1);
    }

    @Test
    void shouldRejectSameAuthorizationKeyWithDifferentPayload() {
        var repository = new InMemoryPaymentRepository();
        var gateway = new CountingGateway();
        var service = service(repository, gateway, new CollectingEventPublisher());
        service.authorize(authorization("order-conflict-01", "25.00"));

        assertThatThrownBy(() -> service.authorize(authorization("order-conflict-01", "26.00")))
                .isInstanceOf(IdempotencyConflictException.class);
        assertThat(gateway.authorizationCalls).hasValue(1);
    }

    @Test
    void shouldReplayCaptureWithoutCallingGatewayAgain() {
        var repository = new InMemoryPaymentRepository();
        var gateway = new CountingGateway();
        var service = service(repository, gateway, new CollectingEventPublisher());
        var authorized = service.authorize(authorization("order-capture-01", "100.00"));
        var command = new CapturePaymentCommand(new PaymentId(authorized.paymentId()),
                new IdempotencyKey("capture-key-0001"), new BigDecimal("40.00"));

        var first = service.capture(command);
        var replay = service.capture(command);

        assertThat(first.capturedAmount()).isEqualByComparingTo("40.00");
        assertThat(replay.idempotentReplay()).isTrue();
        assertThat(gateway.captureCalls).hasValue(1);
    }

    private static PaymentApplicationService service(
            InMemoryPaymentRepository repository,
            PaymentGatewayPort gateway,
            CollectingEventPublisher events) {
        MerchantProfilePort merchants = id -> Optional.of(new MerchantProfile(id, "Demo", true,
                new Money(new BigDecimal("1000.00"), CurrencyCode.PEN)));
        return new PaymentApplicationService(repository, merchants, gateway, events,
                new PaymentAuthorizationPolicy(), new PaymentFactory(), CLOCK);
    }

    private static AuthorizePaymentCommand authorization(String key, String amount) {
        return new AuthorizePaymentCommand(MERCHANT_ID, new IdempotencyKey(key),
                new Money(new BigDecimal(amount), CurrencyCode.PEN),
                new PaymentMethod(PaymentMethodType.CARD_TOKEN, "tok_approved_visa", "4242"));
    }

    private static final class CountingGateway implements PaymentGatewayPort {
        private final AtomicInteger authorizationCalls = new AtomicInteger();
        private final AtomicInteger captureCalls = new AtomicInteger();

        @Override
        public AuthorizationOutcome authorize(PaymentId paymentId, MerchantId merchant, Money amount,
                PaymentMethod method) {
            authorizationCalls.incrementAndGet();
            return AuthorizationOutcome.approved(new AuthorizationCode("AUTH1234"), "gateway-auth");
        }

        @Override
        public CaptureOutcome capture(PaymentId paymentId, AuthorizationCode authorizationCode, Money amount) {
            captureCalls.incrementAndGet();
            return CaptureOutcome.approved("gateway-capture");
        }
    }

    private static final class InMemoryPaymentRepository implements PaymentRepositoryPort {
        private final Map<PaymentId, Payment> payments = new HashMap<>();

        @Override
        public Optional<Payment> findById(PaymentId paymentId) {
            return Optional.ofNullable(payments.get(paymentId));
        }

        @Override
        public Optional<Payment> findByMerchantAndIdempotencyKey(
                MerchantId merchantId,
                IdempotencyKey idempotencyKey) {
            return payments.values().stream()
                    .filter(payment -> payment.merchantId().equals(merchantId))
                    .filter(payment -> payment.authorizationIdempotencyKey().equals(idempotencyKey))
                    .findFirst();
        }

        @Override
        public Payment save(Payment payment) {
            payments.put(payment.getId(), payment);
            return payment;
        }
    }

    private static final class CollectingEventPublisher implements DomainEventPublisherPort {
        private final List<DomainEvent> events = new ArrayList<>();

        @Override
        public void publish(java.util.Collection<DomainEvent> events) {
            this.events.addAll(events);
        }
    }
}
