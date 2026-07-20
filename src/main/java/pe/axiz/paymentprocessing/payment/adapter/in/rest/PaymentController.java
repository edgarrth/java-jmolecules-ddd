package pe.axiz.paymentprocessing.payment.adapter.in.rest;

import java.net.URI;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.jmolecules.architecture.hexagonal.PrimaryAdapter;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import pe.axiz.paymentprocessing.payment.application.port.in.AuthorizePaymentUseCase;
import pe.axiz.paymentprocessing.payment.application.port.in.CapturePaymentUseCase;
import pe.axiz.paymentprocessing.payment.application.port.in.GetPaymentUseCase;
import pe.axiz.paymentprocessing.payment.application.usecase.AuthorizePaymentCommand;
import pe.axiz.paymentprocessing.payment.application.usecase.CapturePaymentCommand;
import pe.axiz.paymentprocessing.payment.domain.model.IdempotencyKey;
import pe.axiz.paymentprocessing.payment.domain.model.MerchantId;
import pe.axiz.paymentprocessing.payment.domain.model.Money;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentId;
import pe.axiz.paymentprocessing.payment.domain.model.PaymentMethod;

@Validated
@RestController
@RequestMapping("/api/v1/payments")
@PrimaryAdapter(name = "PaymentRestApi", description = "API REST para autorización, captura y consulta de pagos.")
public class PaymentController {

    private final AuthorizePaymentUseCase authorizePayment;
    private final CapturePaymentUseCase capturePayment;
    private final GetPaymentUseCase getPayment;

    public PaymentController(
            AuthorizePaymentUseCase authorizePayment,
            CapturePaymentUseCase capturePayment,
            GetPaymentUseCase getPayment) {
        this.authorizePayment = authorizePayment;
        this.capturePayment = capturePayment;
        this.getPayment = getPayment;
    }

    @PostMapping("/authorizations")
    public ResponseEntity<PaymentResponse> authorize(
            @RequestHeader("Idempotency-Key")
            @Size(min = 8, max = 80)
            @Pattern(regexp = "[A-Za-z0-9._:-]+") String idempotencyKey,
            @Valid @RequestBody AuthorizePaymentRequest request) {
        var method = new PaymentMethod(request.paymentMethod().type(), request.paymentMethod().token(),
                request.paymentMethod().last4());
        var command = new AuthorizePaymentCommand(new MerchantId(request.merchantId()),
                new IdempotencyKey(idempotencyKey), new Money(request.amount(), request.currency()), method);
        var response = PaymentResponse.from(authorizePayment.authorize(command));
        return authorizationResponse(response);
    }

    @PostMapping("/{paymentId}/captures")
    public ResponseEntity<PaymentResponse> capture(
            @PathVariable UUID paymentId,
            @RequestHeader("Idempotency-Key")
            @Size(min = 8, max = 80)
            @Pattern(regexp = "[A-Za-z0-9._:-]+") String idempotencyKey,
            @Valid @RequestBody CapturePaymentRequest request) {
        var result = capturePayment.capture(new CapturePaymentCommand(new PaymentId(paymentId),
                new IdempotencyKey(idempotencyKey), request.amount()));
        var response = PaymentResponse.from(result);
        return ResponseEntity.ok()
                .header("Idempotent-Replayed", Boolean.toString(response.idempotentReplay()))
                .body(response);
    }

    @GetMapping("/{paymentId}")
    public ResponseEntity<PaymentResponse> get(@PathVariable UUID paymentId) {
        return ResponseEntity.ok(PaymentResponse.from(getPayment.get(new PaymentId(paymentId))));
    }

    private static ResponseEntity<PaymentResponse> authorizationResponse(PaymentResponse response) {
        var builder = response.idempotentReplay()
                ? ResponseEntity.ok()
                : ResponseEntity.created(URI.create("/api/v1/payments/" + response.paymentId()));
        return builder.header("Idempotent-Replayed", Boolean.toString(response.idempotentReplay())).body(response);
    }
}
