package pe.axiz.paymentprocessing.payment.application.exception;

public final class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String operation) {
        super("La Idempotency-Key ya fue utilizada con datos diferentes para " + operation);
    }
}
