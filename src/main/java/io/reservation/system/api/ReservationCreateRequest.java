package io.reservation.system.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ReservationCreateRequest(

        @NotNull
        Long userId,

        @NotBlank
        String strategy

) {
}