package io.reservation.system.domain.reservation.strategy;

import io.reservation.system.common.exception.BusinessException;
import io.reservation.system.common.exception.ErrorCode;
import io.reservation.system.domain.reservation.Reservation;
import io.reservation.system.domain.reservation.ReservationRepository;
import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotRepository;
import io.reservation.system.infra.redis.RedisStockRollbackFailureService;
import io.reservation.system.infra.redis.RedisLuaStockService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.context.annotation.Lazy;

@Component("redisLua")
@Slf4j
public class RedisLuaStrategy implements ReservationStrategy {

    private final SlotRepository slotRepository;
    private final ReservationRepository reservationRepository;
    private final RedisLuaStockService redisLuaStockService;
    private final RedisStockRollbackFailureService redisStockRollbackFailureService;
    private final RedisLuaStrategy self;

    public RedisLuaStrategy(
            SlotRepository slotRepository,
            ReservationRepository reservationRepository,
            RedisLuaStockService redisLuaStockService,
            RedisStockRollbackFailureService redisStockRollbackFailureService,
            @Lazy RedisLuaStrategy self
    ) {
        this.slotRepository = slotRepository;
        this.reservationRepository = reservationRepository;
        this.redisLuaStockService = redisLuaStockService;
        this.redisStockRollbackFailureService = redisStockRollbackFailureService;
        this.self = self;
    }
    @Override
    public Reservation reserve(Long slotId, Long userId) {
        boolean success = redisLuaStockService.decreaseStock(slotId);
        if (!success) {
            log.debug("Redis Lua stock unavailable. slotId={}, userId={}", slotId, userId);
            throw new BusinessException(ErrorCode.NO_REMAINING_CAPACITY);
        }

        try {
            return self.doReserve(slotId, userId);
        } catch (RuntimeException e) {
            log.error("Redis Lua reservation failed after stock decrease. slotId={}, userId={}", slotId, userId, e);
            try {
                redisLuaStockService.increaseStock(slotId);
            } catch (RuntimeException rollbackException) {
                log.error("Redis Lua stock rollback failed. slotId={}, userId={}", slotId, userId, rollbackException);
                try {
                    redisStockRollbackFailureService.recordFailure(slotId, userId, e, rollbackException);
                } catch (RuntimeException recordException) {
                    log.error(
                            "Redis Lua rollback failure recording failed. slotId={}, userId={}",
                            slotId,
                            userId,
                            recordException
                    );
                }
            }
            throw e;
        }
    }

    @Transactional
    protected Reservation doReserve(Long slotId, Long userId) {
        Slot slot = slotRepository.findById(slotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SLOT_NOT_FOUND));

        return reservationRepository.save(Reservation.create(slot, userId));
    }

    @Override
    public String strategyName() { return "redisLua"; }
}
