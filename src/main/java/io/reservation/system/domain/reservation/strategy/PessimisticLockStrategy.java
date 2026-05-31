package io.reservation.system.domain.reservation.strategy;

import io.reservation.system.common.exception.BusinessException;
import io.reservation.system.common.exception.ErrorCode;
import io.reservation.system.domain.reservation.Reservation;
import io.reservation.system.domain.reservation.ReservationRepository;
import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component("pessimistic")
@RequiredArgsConstructor
@Slf4j
public class PessimisticLockStrategy implements ReservationStrategy {

    private final SlotRepository slotRepository;
    private final ReservationRepository reservationRepository;

    @Transactional
    @Override
    public Reservation reserve(Long slotId, Long userId) {
        try {
            Slot slot = slotRepository.findIdWithPessimisticLock(slotId)
                    .orElseThrow(() -> new BusinessException(ErrorCode.SLOT_NOT_FOUND));


            slot.decreaseCapacity();
            return reservationRepository.save(Reservation.create(slot, userId));
        } catch (BusinessException e) {
            log.debug(
                    "Pessimistic reservation rejected. slotId={}, userId={}, errorCode={}",
                    slotId,
                    userId,
                    e.getErrorCode().getCode()
            );
            throw e;
        } catch (RuntimeException e) {
            log.error("Pessimistic reservation failed. slotId={}, userId={}", slotId, userId, e);
            throw e;
        }
    }

    @Override
    public String strategyName() { return "pessimistic"; }
}
