package io.reservation.system.domain.reservation.strategy;

import io.reservation.system.common.exception.BusinessException;
import io.reservation.system.common.exception.ErrorCode;
import io.reservation.system.domain.reservation.Reservation;
import io.reservation.system.domain.reservation.ReservationRepository;
import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotRepository;
import io.reservation.system.support.ReservationProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;


@Component("optimistic")
@Slf4j
public class OptimisticLockStrategy implements ReservationStrategy {

    private final SlotRepository slotRepository;
    private final ReservationRepository reservationRepository;
    private final ReservationProperties reservationProperties;
    private final OptimisticLockStrategy self;

    public OptimisticLockStrategy(
            SlotRepository slotRepository,
            ReservationRepository reservationRepository,
            ReservationProperties reservationProperties,
            @Lazy OptimisticLockStrategy self
    ) {
        this.slotRepository = slotRepository;
        this.reservationRepository = reservationRepository;
        this.reservationProperties = reservationProperties;
        this.self = self;
    }

    @Override
    public Reservation reserve(Long slotId, Long userId) {
        int maxRetry = reservationProperties.lock().optimistic().maxRetry();
        long retryDelayMs = reservationProperties.lock().optimistic().retryDelayMs();

        for (int attempt = 0; attempt < maxRetry; attempt++) {
            try {
                return self.doReserve(slotId, userId);
            } catch (ObjectOptimisticLockingFailureException e) {
                if (attempt == maxRetry - 1) {
                    log.warn(
                            "Optimistic lock retry exhausted. slotId={}, userId={}, attempts={}",
                            slotId,
                            userId,
                            maxRetry
                    );
                    throw new BusinessException(ErrorCode.CONFLICT_RESERVATION);
                }
                try {
                    log.debug(
                            "Optimistic lock conflict. slotId={}, userId={}, attempt={}, nextDelayMs={}",
                            slotId,
                            userId,
                            attempt + 1,
                            retryDelayMs * (attempt + 1)
                    );
                    Thread.sleep(retryDelayMs * (attempt + 1));
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    log.warn("Optimistic lock retry interrupted. slotId={}, userId={}", slotId, userId);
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
