package io.reservation.system.api;

import io.reservation.system.domain.slot.Slot;
import io.reservation.system.domain.slot.SlotService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/slots")
@RequiredArgsConstructor
public class SlotController {

    private final SlotService slotService;

    @PostMapping
    public SlotResponse createSlot(@Valid @RequestBody SlotCreateRequest request) {
        Slot slot = slotService.createSlot(
                request.name(),
                request.totalCapacity(),
                request.startAt(),
                request.endAt()
        );

        return SlotResponse.from(slot);
    }

    @GetMapping("/{slotId}")
    public SlotResponse getSlot(@PathVariable Long slotId) {
        Slot slot = slotService.getSlot(slotId);
        return SlotResponse.from(slot);
    }
}