package io.reservation.system.domain.reservation.strategy;

import io.reservation.system.common.exception.BusinessException;
import io.reservation.system.common.exception.ErrorCode;
import io.reservation.system.domain.reservation.Reservation;
import io.reservation.system.domain.reservation.ReservationRepository;
import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Lazy;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;


@Component("optimistic")
public class OptimisticLockStrategy implements ReservationStrategy {

    private final SlotRepository slotRepository;
    private final ReservationRepository reservationRepository;
    private final OptimisticLockStrategy self;

    public OptimisticLockStrategy(
            SlotRepository slotRepository,
            ReservationRepository reservationRepository,
            @Lazy OptimisticLockStrategy self
    ) {
        this.slotRepository = slotRepository;
        this.reservationRepository = reservationRepository;
        this.self = self;
    }

    @Override
    public Reservation reserve(Long slotId, Long userId) {
        int maxRetry = 3;

        for (int attempt = 0; attempt < maxRetry; attempt++) {
            try {
                return self.doReserve(slotId, userId);
            } catch (ObjectOptimisticLockingFailureException e) {
                if (attempt == maxRetry - 1) {
                    throw new BusinessException(ErrorCode.CONFLICT_RESERVATION);
                }
                try {
                    Thread.sleep(50L * (attempt + 1));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new BusinessException(ErrorCode.CONFLICT_RESERVATION);
                }
            }
        }
        throw new BusinessException(ErrorCode.CONFLICT_RESERVATION);
    }

    @Transactional
    public Reservation doReserve(Long slotId, Long userId) {
        Slot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SLOT_NOT_FOUND));

        slot.decreaseCapacity();
        return reservationRepository.save(Reservation.create(slot, userId));
    }

    @Override
    public String strategyName() { return "optimistic"; }
}