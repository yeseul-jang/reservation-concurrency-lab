package io.reservation.system.domain.reservation.strategy;

import io.reservation.system.common.exception.BusinessException;
import io.reservation.system.common.exception.ErrorCode;
import io.reservation.system.domain.reservation.Reservation;
import io.reservation.system.domain.reservation.ReservationRepository;
import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotRepository;
import io.reservation.system.infra.redis.RedisLuaStockService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Lazy;

@Component("redisLua")
public class RedisLuaStrategy implements ReservationStrategy {

    private final SlotRepository slotRepository;
    private final ReservationRepository reservationRepository;
    private final RedisLuaStockService redisLuaStockService;
    private final RedisLuaStrategy self;

    public RedisLuaStrategy(
            SlotRepository slotRepository,
            ReservationRepository reservationRepository,
            RedisLuaStockService redisLuaStockService,
            @Lazy RedisLuaStrategy self
    ) {
        this.slotRepository = slotRepository;
        this.reservationRepository = reservationRepository;
        this.redisLuaStockService = redisLuaStockService;
        this.self = self;
    }
    @Override
    public Reservation reserve(Long slotId, Long userId) {
        boolean success = redisLuaStockService.decreaseStock(slotId);
        if (!success) {
            throw new BusinessException(ErrorCode.NO_REMAINING_CAPACITY);
        }

        try {
            return doReserve(slotId, userId);
        } catch (RuntimeException e) {
            redisLuaStockService.increaseStock(slotId); // Redis rollback
            throw e;
        }
    }

    @Transactional
    protected Reservation doReserve(Long slotId, Long userId) {
        Slot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SLOT_NOT_FOUND));

        slot.decreaseCapacity(); // reduce database capacity
        return reservationRepository.save(Reservation.create(slot, userId));
    }

    @Override
    public String strategyName() { return "redisLua"; }
}