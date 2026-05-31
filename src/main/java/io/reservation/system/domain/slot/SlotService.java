package io.reservation.system.domain.slot;

import io.reservation.system.common.exception.BusinessException;
import io.reservation.system.common.exception.ErrorCode;
import io.reservation.system.infra.redis.RedisLuaStockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Slf4j
public class SlotService {

    private final SlotRepository slotRepository;
    private final RedisLuaStockService redisLuaStockService;

    @Transactional
    public Slot createSlot(
            String name,
            int totalCapacity,
            LocalDateTime startAt,
            LocalDateTime endAt
    ) {
        Slot slot = Slot.create(name, totalCapacity, startAt, endAt);
        Slot savedSlot = slotRepository.save(slot);

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    redisLuaStockService.initializeStock(savedSlot.getId(), savedSlot.getTotalCapacity());
                } catch (RuntimeException e) {
                    log.error("Redis stock initialization failed. slotId={}", savedSlot.getId(), e);
                }
            }
        });

        return savedSlot;
    }

    @Transactional(readOnly = true)
    public Slot getSlot(Long slotId) {
        return slotRepository.findById(slotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SLOT_NOT_FOUND));
    }
}
