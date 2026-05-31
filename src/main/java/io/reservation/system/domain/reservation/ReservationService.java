package io.reservation.system.domain.reservation;

import io.reservation.system.common.exception.BusinessException;
import io.reservation.system.common.exception.ErrorCode;
import io.reservation.system.domain.reservation.strategy.ReservationStrategy;
import io.reservation.system.support.ReservationProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
@Slf4j
public class ReservationService {

    private final Map<String, ReservationStrategy> strategies;
    private final ReservationProperties reservationProperties;

    public Reservation reserve(Long slotId, Long userId, String strategy) {
        String strategyName = resolveStrategy(strategy);
        ReservationStrategy reservationStrategy = strategies.get(strategyName);

        if (reservationStrategy == null) {
            log.warn("Unknown reservation strategy. slotId={}, userId={}, strategy={}", slotId, userId, strategyName);
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }

        log.debug("Reserve request resolved. slotId={}, userId={}, strategy={}", slotId, userId, strategyName);
        return reservationStrategy.reserve(slotId, userId);
    }

    private String resolveStrategy(String strategy) {
        if (strategy == null || strategy.isBlank()) {
            return reservationProperties.strategy().defaultStrategy();
        }
        return strategy;
    }
}
