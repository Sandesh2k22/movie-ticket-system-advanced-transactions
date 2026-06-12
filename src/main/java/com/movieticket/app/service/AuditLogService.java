package com.movieticket.app.service;

import com.movieticket.app.entity.TransactionLog;
import com.movieticket.app.repository.TransactionLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogService {

    private final TransactionLogRepository transactionLogRepository;

    // PROPAGATION.REQUIRES_NEW -> always starts a brand-new transaction,
    // suspending the caller's transaction.
    //
    // BookingService calls this from inside bookTicket(). If the booking
    // later rolls back (e.g. payment fails), this audit row is still
    // COMMITTED, because it ran in its own independent transaction.
    // Check the transaction_logs table after a failed booking - the
    // "BOOKING_CREATED" row will be there even though the booking itself
    // was rolled back.
    //
    // NOTE: this only works because AuditLogService is a SEPARATE bean.
    // If bookTicket() called a @Transactional(REQUIRES_NEW) method on
    // itself (this.logIndependently(...)), Spring's proxy would never
    // intercept the call and the annotation would be silently ignored.
    // This is the classic "self-invocation" pitfall with @Transactional.
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void logIndependently(String event, String message) {
        save(event, message);
    }

    // PROPAGATION.REQUIRED (the default) -> joins the caller's existing
    // transaction if one is active. If BookingService called THIS method
    // instead, the audit row would be part of the same transaction as the
    // booking and would disappear too on rollback. Swap the call in
    // BookingService to compare the two behaviours side by side.
    @Transactional(propagation = Propagation.REQUIRED)
    public void logWithinCallerTransaction(String event, String message) {
        save(event, message);
    }

    private void save(String event, String message) {
        TransactionLog entry = TransactionLog.builder()
                .event(event)
                .message(message)
                .createdAt(LocalDateTime.now())
                .build();
        transactionLogRepository.save(entry);
        log.info("[AUDIT] {} -> {}", event, message);
    }
}
