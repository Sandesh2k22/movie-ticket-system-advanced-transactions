package com.movieticket.app.service;

import com.movieticket.app.entity.Booking;
import com.movieticket.app.entity.Payment;
import com.movieticket.app.entity.PaymentStatus;
import com.movieticket.app.exception.InsufficientFundsException;
import com.movieticket.app.exception.PaymentDeclinedException;
import com.movieticket.app.repository.PaymentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final PaymentRepository paymentRepository;

    // Simulates a payment gateway. paymentMethod drives the different
    // rollback scenarios used for learning:
    //
    //  "INSUFFICIENT_FUNDS" -> InsufficientFundsException (UNCHECKED)
    //                          Spring rolls back automatically.
    //
    //  "EXPIRED_CARD"       -> PaymentDeclinedException (CHECKED)
    //                          Spring does NOT roll back by default for
    //                          checked exceptions - BookingService must
    //                          declare rollbackFor = PaymentDeclinedException.
    //
    //  anything else        -> payment succeeds.
    //
    // No @Transactional here on purpose: this method only does ONE
    // repository call (or throws before that). It will simply join
    // whatever transaction BookingService.bookTicket() already started
    // (propagation REQUIRED, the default).
    public Payment processPayment(Booking booking, String paymentMethod) throws PaymentDeclinedException {
        log.info("STEP 4: Processing payment of {} for booking {} via '{}'",
                booking.getAmount(), booking.getId(), paymentMethod);

        if ("INSUFFICIENT_FUNDS".equalsIgnoreCase(paymentMethod)) {
            throw new InsufficientFundsException(
                    "Payment declined: insufficient funds for booking " + booking.getId());
        }

        if ("EXPIRED_CARD".equalsIgnoreCase(paymentMethod)) {
            throw new PaymentDeclinedException(
                    "Payment declined: card expired for booking " + booking.getId());
        }

        Payment payment = Payment.builder()
                .booking(booking)
                .amount(booking.getAmount())
                .paymentMethod(paymentMethod)
                .status(PaymentStatus.SUCCESS)
                .paidAt(LocalDateTime.now())
                .build();

        return paymentRepository.save(payment);
    }
}
