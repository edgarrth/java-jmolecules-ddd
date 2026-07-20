package pe.axiz.paymentprocessing.payment.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import org.jmolecules.architecture.hexagonal.Application;
import org.jmolecules.event.types.DomainEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.axiz.paymentprocessing.payment.application.exception.IdempotencyConflictException;
import pe.axiz.paymentprocessing.payment.application.port.in.AuthorizePaymentUseCase;
import pe.axiz.paymentprocessing.payment.application.port.in.CapturePaymentUseCase;
import pe.axiz.paymentprocessing.payment.application.port.in.GetPaymentUseCase;
import pe.axiz.paymentprocessing.payment.application.port.out.DomainEventPublisherPort;
import pe.axiz.paymentprocessing.payment.application.port.out.MerchantProfilePort;
import pe.axiz.paymentprocessing.payment.application.port.out.PaymentGatewayPort;
import pe.axiz.paymentprocessing.payment.application.port.out.PaymentRepositoryPort;
import pe.axiz.paymentprocessing.payment.application.usecase.AuthorizePaymentCommand;
import pe.axiz.paymentprocessing.payment.application.usecase.CapturePaymentCommand;
import pe.axiz.paymentprocessing.payment.application.usecase.PaymentResult;
import pe.axiz.paymentprocessing.payment.domain.exception.MerchantNotFoundException;
import pe.axiz.paymentprocessing.payment.domain.exception.PaymentNotFoundException;
import pe.axiz.paymentprocessing.payment.domain.model.AuthorizationOutcome;
import pe.axiz.paymentprocessing.payment.domain.model.CaptureOutcome;
import pe.axiz.paymentprocessing.payment.domain.model.MerchantProfile;
import pe.axiz.paymentprocessing.payment.domain.model.Money;
import pe.axiz.paymentprocessing.payment.domain.model.Payment;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentAttempt;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentId;
import pe.axiz.paymentprocessing.payment.domain.service.PaymentAuthorizationPolicy;
import pe.axiz.paymentprocessing.payment.domain.service.PaymentFactory;

@Application
@Service
@Transactional
public class PaymentApplicationService implements AuthorizePaymentUseCase, CapturePaymentUseCase, GetPaymentUseCase {

    private final PaymentRepositoryPort paymentRepository;
    private final MerchantProfilePort merchantProfilePort;
    private final PaymentGatewayPort paymentGateway;
    private final DomainEventPublisherPort eventPublisher;
    private final PaymentAuthorizationPolicy authorizationPolicy;
    private final PaymentFactory paymentFactory;
    private final Clock clock;

    public PaymentApplicationService(
            PaymentRepositoryPort paymentRepository,
            MerchantProfilePort merchantProfilePort,
            PaymentGatewayPort paymentGateway,
            DomainEventPublisherPort eventPublisher,
            PaymentAuthorizationPolicy authorizationPolicy,
            PaymentFactory paymentFactory,
            Clock clock) {
        this.paymentRepository = paymentRepository;
        this.merchantProfilePort = merchantProfilePort;
        this.paymentGateway = paymentGateway;
        this.eventPublisher = eventPublisher;
        this.authorizationPolicy = authorizationPolicy;
        this.paymentFactory = paymentFactory;
        this.clock = clock;
    }

    @Override
    public PaymentResult authorize(AuthorizePaymentCommand command) {
        return paymentRepository.findByMerchantAndIdempotencyKey(command.merchantId(), command.idempotencyKey())
                .map(payment -> replayAuthorization(payment, command))
                .orElseGet(() -> processNewAuthorization(command));
    }

    private PaymentResult replayAuthorization(Payment payment, AuthorizePaymentCommand command) {
        if (!payment.matchesAuthorizationRequest(command.amount(), command.paymentMethod())) {
            throw new IdempotencyConflictException("la autorización");
        }
        return toResult(payment, true);
    }

    private PaymentResult processNewAuthorization(AuthorizePaymentCommand command) {
        MerchantProfile merchant = merchantProfilePort.findById(command.merchantId())
                .orElseThrow(() -> new MerchantNotFoundException(command.merchantId()));
        authorizationPolicy.validate(merchant, command.amount());

        Instant now = clock.instant();
        Payment payment = paymentFactory.createAuthorization(command.merchantId(), command.idempotencyKey(),
                command.amount(), command.paymentMethod(), now);
        AuthorizationOutcome outcome = paymentGateway.authorize(payment.getId(), command.merchantId(),
                command.amount(), command.paymentMethod());
        payment.recordAuthorization(outcome, now);
        return persistAndPublish(payment, false);
    }

    @Override
    public PaymentResult capture(CapturePaymentCommand command) {
        Payment payment = paymentRepository.findById(command.paymentId())
                .orElseThrow(() -> new PaymentNotFoundException(command.paymentId()));
        Money amount = new Money(command.amount(), payment.authorizedAmount().currency());

        var previousAttempt = payment.captureAttempt(command.idempotencyKey());
        if (previousAttempt.isPresent()) {
            return replayCapture(payment, amount, previousAttempt.orElseThrow());
        }

        payment.validateCapture(amount);
        CaptureOutcome outcome = paymentGateway.capture(payment.getId(),
                payment.authorizationCode().orElseThrow(() -> new IllegalStateException("Pago sin autorización")), amount);
        payment.recordCapture(command.idempotencyKey(), amount, outcome, clock.instant());
        return persistAndPublish(payment, false);
    }

    private PaymentResult replayCapture(Payment payment, Money amount, PaymentAttempt attempt) {
        if (!attempt.amount().equals(amount)) {
            throw new IdempotencyConflictException("la captura");
        }
        return toResult(payment, true);
    }

    @Override
    @Transactional(readOnly = true)
    public PaymentResult get(PaymentId paymentId) {
        return paymentRepository.findById(paymentId)
                .map(payment -> toResult(payment, false))
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));
    }

    private PaymentResult persistAndPublish(Payment payment, boolean replayed) {
        List<DomainEvent> events = payment.pullDomainEvents();
        Payment saved = paymentRepository.save(payment);
        eventPublisher.publish(events);
        return toResult(saved, replayed);
    }

    private static PaymentResult toResult(Payment payment, boolean replayed) {
        return new PaymentResult(
                payment.getId().value(),
                payment.merchantId().value(),
                payment.status().name(),
                payment.authorizedAmount().amount(),
                payment.capturedAmount().amount(),
                payment.authorizedAmount().currency().name(),
                payment.paymentMethod().type().name(),
                payment.paymentMethod().masked(),
                payment.authorizationCode().map(code -> code.value()).orElse(null),
                payment.declineReason().map(reason -> reason.code()).orElse(null),
                payment.declineReason().map(reason -> reason.message()).orElse(null),
                payment.createdAt(),
                payment.updatedAt(),
                replayed);
    }
}
