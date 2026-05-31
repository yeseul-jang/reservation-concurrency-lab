package io.reservation.system.api;

import jakarta.validation.constraints.NotNull;

public record ReservationCreateRequest(

        @NotNull
        Long userId,

        String strategy

) {
}
