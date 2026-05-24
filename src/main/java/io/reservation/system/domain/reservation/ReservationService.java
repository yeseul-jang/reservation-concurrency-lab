package io.reservation.system.domain.reservation;

import io.reservation.system.domain.reservation.strategy.ReservationStrategy;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class ReservationService {

    private final Map<String, ReservationStrategy> strategies;

    public Reservation reserve(Long slotId, Long userId, String strategy) {
        ReservationStrategy reservationStrategy = strategies.get(strategy);

        if (reservationStrategy == null) {
            throw new IllegalArgumentException("Unknown strategy: " + strategy);
        }

        return reservationStrategy.reserve(slotId, userId);
    }
}