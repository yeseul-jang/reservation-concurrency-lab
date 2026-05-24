package io.reservation.system.api;

import io.reservation.system.domain.reservation.Reservation;
import io.reservation.system.domain.reservation.ReservationStatus;

public record ReservationResponse(
        Long reservationId,
        Long slotId,
        Long userId,
        ReservationStatus status
) {

    public static ReservationResponse from(Reservation reservation) {
        return new ReservationResponse(
                reservation.getId(),
                reservation.getSlot().getId(),
                reservation.getUserId(),
                reservation.getStatus()
        );
    }
}