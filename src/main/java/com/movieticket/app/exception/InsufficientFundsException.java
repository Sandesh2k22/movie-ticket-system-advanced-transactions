package com.movieticket.app.exception;

// Unchecked: used to simulate a failed payment and demonstrate the
// DEFAULT rollback behaviour of @Transactional (no rollbackFor needed).
public class InsufficientFundsException extends RuntimeException {

    public InsufficientFundsException(String message) {
        super(message);
    }
}
