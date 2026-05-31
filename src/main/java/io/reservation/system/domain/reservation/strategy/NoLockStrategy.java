package io.reservation.system.domain.reservation.strategy;

import io.reservation.system.common.exception.BusinessException;
import io.reservation.system.common.exception.ErrorCode;
import io.reservation.system.domain.reservation.Reservation;
import io.reservation.system.domain.reservation.ReservationRepository;
import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component("noLock")
@RequiredArgsConstructor
public class NoLockStrategy implements ReservationStrategy {

    private final SlotRepository slotRepository;
    private final ReservationRepository reservationRepository;

    @Transactional
    @Override
    public Reservation reserve(Long slotId, Long userId) {
        Slot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SLOT_NOT_FOUND));

        // Intentionally bypasses capacity validation to reproduce overbooking in concurrency tests.
        // This strategy exists only as a baseline for comparing lock strategies.
        slot.decreaseCapacityWithoutValidation();
        return reservationRepository.save(Reservation.create(slot, userId));
    }

    @Override
    public String strategyName() { return "noLock"; }
}
