package com.movieticket.app.service;

import com.movieticket.app.dto.BookingRequest;
import com.movieticket.app.dto.BookingResponse;
import com.movieticket.app.entity.Booking;
import com.movieticket.app.entity.BookingStatus;
import com.movieticket.app.entity.Customer;
import com.movieticket.app.entity.Movie;
import com.movieticket.app.entity.Payment;
import com.movieticket.app.entity.Seat;
import com.movieticket.app.entity.SeatStatus;
import com.movieticket.app.exception.PaymentDeclinedException;
import com.movieticket.app.exception.ResourceNotFoundException;
import com.movieticket.app.exception.SeatNotAvailableException;
import com.movieticket.app.repository.BookingRepository;
import com.movieticket.app.repository.CustomerRepository;
import com.movieticket.app.repository.MovieRepository;
import com.movieticket.app.repository.PaymentRepository;
import com.movieticket.app.repository.SeatRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class BookingService {

    private final BookingRepository bookingRepository;
    private final SeatRepository seatRepository;
    private final MovieRepository movieRepository;
    private final CustomerRepository customerRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;
    private final AuditLogService auditLogService;

    // ----------------------------------------------------------------
    // THE CORE TRANSACTION BOUNDARY of this app.
    //
    // Why @Transactional at the SERVICE layer (not the controller or the
    // repository)?
    //  - The controller's job is HTTP request/response handling, not data
    //    consistency.
    //  - Each repository.save() is its own mini-transaction by default.
    //    Without one transaction wrapping all of them, "lock seat",
    //    "create booking" and "process payment" could each commit on their
    //    own - so a payment failure could leave a PENDING booking and a
    //    LOCKED seat behind forever.
    //  - The service layer is where the business use case ("book a ticket")
    //    is defined, so that is where the boundary belongs.
    //
    // rollbackFor:
    //  - By default Spring rolls back on unchecked exceptions
    //    (RuntimeException) but COMMITS on checked exceptions.
    //    processPayment() can throw the checked PaymentDeclinedException, so
    //    it must be listed here explicitly - otherwise a declined card would
    //    commit a LOCKED seat / PENDING booking even though payment failed.
    //
    // isolation:
    //  - READ_COMMITTED stops this transaction from reading another
    //    transaction's uncommitted seat update. Combined with the @Version
    //    field on Seat (optimistic locking), if two customers race for the
    //    same seat, the second one to commit fails with
    //    OptimisticLockingFailureException (handled in
    //    GlobalExceptionHandler) instead of silently double-booking the seat.
    // ----------------------------------------------------------------
    @Transactional(rollbackFor = PaymentDeclinedException.class, isolation = Isolation.READ_COMMITTED)
    public BookingResponse bookTicket(BookingRequest request) throws PaymentDeclinedException {

        // STEP 1: Check seat availability
        Seat seat = seatRepository.findById(request.getSeatId())
                .orElseThrow(() -> new ResourceNotFoundException("Seat not found with id: " + request.getSeatId()));
        log.info("STEP 1: Seat {} availability = {}", seat.getSeatNumber(), seat.getStatus());

        if (seat.getStatus() != SeatStatus.AVAILABLE) {
            throw new SeatNotAvailableException("Seat " + seat.getSeatNumber() + " is not available");
        }

        Movie movie = movieRepository.findById(request.getMovieId())
                .orElseThrow(() -> new ResourceNotFoundException("Movie not found with id: " + request.getMovieId()));

        Customer customer = customerRepository.findById(request.getCustomerId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found with id: " + request.getCustomerId()));

        // STEP 2: Lock the seat so nobody else can book it while we take payment.
        // The @Version column on Seat is bumped on this save, which is what
        // makes a concurrent booking attempt fail instead of silently
        // overwriting this change.
        seat.setStatus(SeatStatus.LOCKED);
        seatRepository.save(seat);
        log.info("STEP 2: Seat {} LOCKED", seat.getSeatNumber());

        // STEP 3: Create the booking record (status = PENDING)
        Booking booking = Booking.builder()
                .customer(customer)
                .movie(movie)
                .seat(seat)
                .amount(movie.getTicketPrice())
                .status(BookingStatus.PENDING)
                .bookedAt(LocalDateTime.now())
                .build();
        booking = bookingRepository.save(booking);
        log.info("STEP 3: Booking {} created with status PENDING", booking.getId());

        // Independent audit trail - written in its OWN transaction
        // (Propagation.REQUIRES_NEW), so it survives even if everything
        // below this line gets rolled back.
        auditLogService.logIndependently("BOOKING_CREATED",
                "Booking " + booking.getId() + " created for seat " + seat.getSeatNumber());

        // STEP 4: Process payment.
        // If this throws (checked or unchecked), Spring marks the whole
        // transaction for rollback. Steps 2 and 3 above are undone:
        //  - the Booking insert is rolled back
        //  - the Seat update (LOCKED) is rolled back -> seat goes back to AVAILABLE
        Payment payment = paymentService.processPayment(booking, request.getPaymentMethod());
        log.info("STEP 4: Payment {} completed with status {}", payment.getId(), payment.getStatus());

        // STEP 5: Confirm booking
        booking.setStatus(BookingStatus.CONFIRMED);
        seat.setStatus(SeatStatus.BOOKED);
        bookingRepository.save(booking);
        seatRepository.save(seat);
        log.info("STEP 5: Booking {} CONFIRMED, seat {} BOOKED", booking.getId(), seat.getSeatNumber());

        auditLogService.logIndependently("BOOKING_CONFIRMED",
                "Booking " + booking.getId() + " confirmed for seat " + seat.getSeatNumber());

        return toResponse(booking, payment);
    }

    // Cancels a booking and releases its seat. Both updates must succeed or
    // fail together, which is why they share one @Transactional boundary.
    @Transactional
    public BookingResponse cancelBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));

        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new SeatNotAvailableException("Booking " + bookingId + " is already cancelled");
        }

        Seat seat = booking.getSeat();
        log.info("Cancelling booking {} and releasing seat {}", bookingId, seat.getSeatNumber());

        booking.setStatus(BookingStatus.CANCELLED);
        seat.setStatus(SeatStatus.AVAILABLE);

        bookingRepository.save(booking);
        seatRepository.save(seat);

        auditLogService.logIndependently("BOOKING_CANCELLED",
                "Booking " + bookingId + " cancelled, seat " + seat.getSeatNumber() + " released");

        return toResponse(booking, paymentRepository.findByBookingId(bookingId).orElse(null));
    }

    @Transactional(readOnly = true)
    public BookingResponse getBooking(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));
        return toResponse(booking, paymentRepository.findByBookingId(bookingId).orElse(null));
    }

    private BookingResponse toResponse(Booking booking, Payment payment) {
        return BookingResponse.builder()
                .bookingId(booking.getId())
                .customerName(booking.getCustomer().getName())
                .movieTitle(booking.getMovie().getTitle())
                .seatNumber(booking.getSeat().getSeatNumber())
                .amount(booking.getAmount())
                .bookingStatus(booking.getStatus())
                .paymentStatus(payment != null ? payment.getStatus() : null)
                .message(buildMessage(booking))
                .build();
    }

    private String buildMessage(Booking booking) {
        return switch (booking.getStatus()) {
            case CONFIRMED -> "Booking confirmed! Enjoy the movie.";
            case PENDING -> "Booking is pending payment.";
            case FAILED -> "Booking failed.";
            case CANCELLED -> "Booking has been cancelled and the seat is now available.";
        };
    }
}
