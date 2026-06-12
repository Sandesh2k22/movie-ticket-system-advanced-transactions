package com.movieticket.app.exception;

// Unchecked: Spring rolls back the surrounding @Transactional method
// automatically when this is thrown - no extra config needed.
public class SeatNotAvailableException extends RuntimeException {

    public SeatNotAvailableException(String message) {
        super(message);
    }
}
