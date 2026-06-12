package com.movieticket.app.exception;

// CHECKED exception (extends Exception, not RuntimeException).
// By default Spring does NOT roll back a transaction for checked exceptions,
// so BookingService.bookTicket() must declare
// @Transactional(rollbackFor = PaymentDeclinedException.class)
// for this to roll back the booking too.
public class PaymentDeclinedException extends Exception {

    public PaymentDeclinedException(String message) {
        super(message);
    }
}
