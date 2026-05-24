package io.reservation.system.domain.reservation;

import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import io.reservation.system.infra.redis.RedisStockService;



@Service
@RequiredArgsConstructor
public class ReservationService {

    private final ReservationRepository reservationRepository;
    private final SlotRepository slotRepository;

    private final RedisStockService redisStockService;

    @Transactional
    public Reservation reserve(Long slotId, Long userId) {
        return reserveWithPessimisticLock(slotId, userId);
    }

    @Transactional
    public Reservation reserveWithOptimisticLock(Long slotId, Long userId) {
        Slot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new IllegalArgumentException("Slot not found"));

        slot.decreaseCapacity();

        Reservation reservation = Reservation.create(slot, userId);
        return reservationRepository.save(reservation);
    }

    @Transactional
    public Reservation reserveWithPessimisticLock(Long slotId, Long userId) {
        Slot slot = slotRepository.findIdWithPessimisticLock(slotId)
                .orElseThrow(() -> new IllegalArgumentException("Slot not found"));

        slot.decreaseCapacity();

        Reservation reservation = Reservation.create(slot, userId);
        return reservationRepository.save(reservation);
    }

    @Transactional
    public Reservation reserveWithRedis(Long slotId, Long userId) {
        boolean stockAvailable = redisStockService.decreaseStock(slotId);

        if (!stockAvailable) {
            throw new IllegalStateException("No remaining capacity");
        }

        try {
            Slot slot = slotRepository.findById(slotId)
                    .orElseThrow(() -> new IllegalArgumentException("Slot not found"));

            Reservation reservation = Reservation.create(slot, userId);
            return reservationRepository.save(reservation);
        } catch (RuntimeException e) {
            redisStockService.increaseStock(slotId);
            throw e;
        }
    }
}