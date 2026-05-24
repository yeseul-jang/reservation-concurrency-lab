package io.reservation.system.domain.slot;

import io.reservation.system.common.exception.BusinessException;
import io.reservation.system.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class SlotService {

    private final SlotRepository slotRepository;

    @Transactional
    public Slot createSlot(
            String name,
            int totalCapacity,
            LocalDateTime startAt,
            LocalDateTime endAt
    ) {
        Slot slot = Slot.create(name, totalCapacity, startAt, endAt);
        return slotRepository.save(slot);
    }

    @Transactional(readOnly = true)
    public Slot getSlot(Long slotId) {
        return slotRepository.findById(slotId)
                .orElseThrow(() -> new BusinessException(ErrorCode.SLOT_NOT_FOUND));
    }
}