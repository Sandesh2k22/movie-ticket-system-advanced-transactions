package com.movieticket.app.dto;

import com.movieticket.app.entity.BookingStatus;
import com.movieticket.app.entity.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BookingResponse {

    private Long bookingId;
    private String customerName;
    private String movieTitle;
    private String seatNumber;
    private BigDecimal amount;
    private BookingStatus bookingStatus;
    private PaymentStatus paymentStatus;
    private String message;
}
