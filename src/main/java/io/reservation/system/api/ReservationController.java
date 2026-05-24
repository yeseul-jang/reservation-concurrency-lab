package io.reservation.system.api;

import io.reservation.system.domain.reservation.Reservation;
import io.reservation.system.domain.reservation.ReservationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/slots/{slotId}/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;

    @PostMapping
    public ReservationResponse reserve(
            @PathVariable Long slotId,
            @Valid @RequestBody ReservationCreateRequest request
    ) {

        Reservation reservation = reservationService.reserve(
                slotId,
                request.userId(),
                request.strategy()
        );

        return ReservationResponse.from(reservation);
    }
}