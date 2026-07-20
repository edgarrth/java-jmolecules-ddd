package pe.axiz.paymentprocessing.payment.adapter.in.rest;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import pe.axiz.paymentprocessing.payment.application.exception.IdempotencyConflictException;
import pe.axiz.paymentprocessing.payment.domain.exception.DomainRuleViolationException;
import pe.axiz.paymentprocessing.payment.domain.exception.MerchantNotFoundException;
import pe.axiz.paymentprocessing.payment.domain.exception.PaymentNotFoundException;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(PaymentNotFoundException.class)
    ResponseEntity<ProblemDetail> handlePaymentNotFound(PaymentNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler(MerchantNotFoundException.class)
    ResponseEntity<ProblemDetail> handleMerchantNotFound(MerchantNotFoundException exception) {
        return problem(HttpStatus.NOT_FOUND, "MERCHANT_NOT_FOUND", exception.getMessage());
    }

    @ExceptionHandler(IdempotencyConflictException.class)
    ResponseEntity<ProblemDetail> handleIdempotencyConflict(IdempotencyConflictException exception) {
        return problem(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT", exception.getMessage());
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> handleConcurrentModification(OptimisticLockingFailureException exception) {
        return problem(HttpStatus.CONFLICT, "CONCURRENT_PAYMENT_MODIFICATION",
                "El pago fue modificado concurrentemente; vuelva a consultar antes de reintentar");
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> handleIntegrityConflict(DataIntegrityViolationException exception) {
        return problem(HttpStatus.CONFLICT, "PAYMENT_CONFLICT",
                "La operación entra en conflicto con una transacción ya registrada");
    }

    @ExceptionHandler(DomainRuleViolationException.class)
    ResponseEntity<ProblemDetail> handleDomainRule(DomainRuleViolationException exception) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, exception.code(), exception.getMessage());
    }

    @ExceptionHandler({IllegalArgumentException.class, HttpMessageNotReadableException.class,
            ConstraintViolationException.class})
    ResponseEntity<ProblemDetail> handleBadRequest(Exception exception) {
        return problem(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", exception.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> handleValidation(MethodArgumentNotValidException exception) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "La solicitud contiene errores");
        detail.setTitle("Solicitud inválida");
        detail.setType(URI.create("urn:problem:validation-error"));
        detail.setProperty("code", "VALIDATION_ERROR");
        Map<String, String> fields = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(error -> fields.putIfAbsent(error.getField(), error.getDefaultMessage()));
        detail.setProperty("fields", fields);
        return ResponseEntity.badRequest().body(detail);
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String code, String message) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status,
                message == null ? status.getReasonPhrase() : message);
        detail.setTitle(status.getReasonPhrase());
        detail.setType(URI.create("urn:problem:" + code.toLowerCase().replace('_', '-')));
        detail.setProperty("code", code);
        return ResponseEntity.status(status).body(detail);
    }
}
