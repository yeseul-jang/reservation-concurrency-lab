package io.reservation.system.api;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;

import java.time.LocalDateTime;

public record SlotCreateRequest(
        @NotBlank
        String name,

        @Positive
        int totalCapacity,

        @Future
        LocalDateTime startAt,

        @Future
        LocalDateTime endAt
) {
}
