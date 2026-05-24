package io.reservation.system.api;

import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotStatus;

import java.time.LocalDateTime;

public record SlotResponse(
        Long id,
        String name,
        int totalCapacity,
        int remainingCapacity,
        SlotStatus status,
        LocalDateTime startAt,
        LocalDateTime endAt
) {
    public static SlotResponse from(Slot slot) {
        return new SlotResponse(
                slot.getId(),
                slot.getName(),
                slot.getTotalCapacity(),
                slot.getRemainingCapacity(),
                slot.getStatus(),
                slot.getStartAt(),
                slot.getEndAt()
        );
    }
}