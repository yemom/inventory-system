package com.inventory.backend.chapa;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Periodically reclaims expired temporary stock reservations and abandoned
 * pending Chapa checkouts across all tenants.
 *
 * <p>Safe under concurrent multi-instance execution: {@link ChapaPaymentService#reclaimExpiredReservations()}
 * processes each candidate sale in its own short transaction under pessimistic
 * row locks in deterministic order ({@code SaleOrder -> ChapaTransaction -> StockReservation}).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class StockReservationExpirationScheduler {

    private final ChapaPaymentService chapaPaymentService;

    @Scheduled(fixedDelayString = "${chapa.reservation-reclaim-delay-ms:60000}")
    public void sweepExpiredReservations() {
        try {
            int reclaimed = chapaPaymentService.reclaimExpiredReservations();
            if (reclaimed > 0) {
                log.info("chapa.scheduler reclaimed {} expired reservation/checkout record(s)", reclaimed);
            }
        } catch (Exception e) {
            log.error("chapa.scheduler failed during expired reservation sweep: {}", e.getMessage(), e);
        }
    }
}
