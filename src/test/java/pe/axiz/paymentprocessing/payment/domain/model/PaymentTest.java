package pe.axiz.paymentprocessing.payment.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import pe.axiz.paymentprocessing.payment.domain.exception.DomainRuleViolationException;
import pe.axiz.paymentprocessing.payment.domain.service.PaymentFactory;

class PaymentTest {

    private final PaymentFactory factory = new PaymentFactory();
    private final Instant now = Instant.parse("2026-07-18T12:00:00Z");

    @Test
    void shouldAuthorizeAndCaptureInTwoSteps() {
        Payment payment = newPayment("150.00");
        payment.recordAuthorization(AuthorizationOutcome.approved(new AuthorizationCode("ABC12345"), "gw-1"), now);

        payment.recordCapture(new IdempotencyKey("capture-00000001"), money("50.00"),
                CaptureOutcome.approved("gw-2"), now.plusSeconds(1));
        assertThat(payment.status()).isEqualTo(PaymentStatus.PARTIALLY_CAPTURED);
        assertThat(payment.capturedAmount().amount()).isEqualByComparingTo("50.00");

        payment.recordCapture(new IdempotencyKey("capture-00000002"), money("100.00"),
                CaptureOutcome.approved("gw-3"), now.plusSeconds(2));
        assertThat(payment.status()).isEqualTo(PaymentStatus.CAPTURED);
        assertThat(payment.capturedAmount().amount()).isEqualByComparingTo("150.00");
        assertThat(payment.attempts()).hasSize(3);
        assertThat(payment.pullDomainEvents()).hasSize(3);
    }

    @Test
    void shouldRejectCaptureAboveAuthorizedAmountBeforeCallingAnAdapter() {
        Payment payment = newPayment("100.00");
        payment.recordAuthorization(AuthorizationOutcome.approved(new AuthorizationCode("ABC12345"), "gw-1"), now);

        assertThatThrownBy(() -> payment.validateCapture(money("100.01")))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining("no puede exceder");
    }

    @Test
    void shouldKeepDeclinedPaymentNonCapturable() {
        Payment payment = newPayment("100.00");
        payment.recordAuthorization(AuthorizationOutcome.declined(
                new DeclineReason("INSUFFICIENT_FUNDS", "Fondos insuficientes"), "gw-1"), now);

        assertThat(payment.status()).isEqualTo(PaymentStatus.DECLINED);
        assertThatThrownBy(() -> payment.validateCapture(money("10.00")))
                .isInstanceOf(DomainRuleViolationException.class)
                .hasMessageContaining("Solo se puede capturar");
    }

    @Test
    void shouldFindCaptureAttemptByIdempotencyKey() {
        Payment payment = newPayment("100.00");
        payment.recordAuthorization(AuthorizationOutcome.approved(new AuthorizationCode("ABC12345"), "gw-1"), now);
        IdempotencyKey captureKey = new IdempotencyKey("capture-00000003");
        payment.recordCapture(captureKey, money("25.00"), CaptureOutcome.approved("gw-2"), now.plusSeconds(1));

        assertThat(payment.captureAttempt(captureKey))
                .isPresent()
                .get()
                .extracting(PaymentAttempt::amount)
                .isEqualTo(money("25.00"));
    }

    private Payment newPayment(String amount) {
        return factory.createAuthorization(
                new MerchantId(UUID.fromString("11111111-1111-1111-1111-111111111111")),
                new IdempotencyKey("authorization-123"),
                money(amount),
                new PaymentMethod(PaymentMethodType.CARD_TOKEN, "tok_approved_visa", "4242"),
                now);
    }

    private static Money money(String amount) {
        return new Money(new BigDecimal(amount), CurrencyCode.PEN);
    }
}
