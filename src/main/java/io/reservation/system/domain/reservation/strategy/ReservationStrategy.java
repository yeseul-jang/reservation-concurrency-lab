package io.reservation.system.domain.reservation.strategy;

import io.reservation.system.domain.reservation.Reservation;

public interface ReservationStrategy {
    Reservation reserve(Long slotId, Long userId);
    String strategyName();
}