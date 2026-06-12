package com.movieticket.app.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingRequest {

    @NotNull(message = "customerId is required")
    private Long customerId;

    @NotNull(message = "movieId is required")
    private Long movieId;

    @NotNull(message = "seatId is required")
    private Long seatId;

    // Drives the payment-simulation in PaymentService so each transaction
    // scenario can be triggered on demand:
    //  "CARD"               -> success, booking CONFIRMED
    //  "INSUFFICIENT_FUNDS" -> UNCHECKED exception -> auto rollback
    //  "EXPIRED_CARD"       -> CHECKED exception   -> rollback only because
    //                          BookingService declares rollbackFor
    @NotBlank(message = "paymentMethod is required")
    private String paymentMethod;
}
