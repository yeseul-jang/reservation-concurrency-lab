package io.reservation.system.domain.slot;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import io.reservation.system.common.exception.BusinessException;
import io.reservation.system.common.exception.ErrorCode;

@Getter
@Entity
@Table(name = "slots")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Slot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private int totalCapacity;

    @Column(nullable = false)
    private int remainingCapacity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SlotStatus status;

    @Column(nullable = false)
    private LocalDateTime startAt;

    @Column(nullable = false)
    private LocalDateTime endAt;

    @Version
    private Long version;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    private Slot(
            String name,
            int totalCapacity,
            LocalDateTime startAt,
            LocalDateTime endAt
    ) {
        validateCapacity(totalCapacity);
        validatePeriod(startAt, endAt);

        this.name = name;
        this.totalCapacity = totalCapacity;
        this.remainingCapacity = totalCapacity;
        this.status = SlotStatus.OPEN;
        this.startAt = startAt;
        this.endAt = endAt;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public static Slot create(
            String name,
            int totalCapacity,
            LocalDateTime startAt,
            LocalDateTime endAt
    ) {
        return new Slot(name, totalCapacity, startAt, endAt);
    }

    public void decreaseCapacity() {
        if (this.remainingCapacity <= 0) {
            throw new BusinessException(ErrorCode.NO_REMAINING_CAPACITY);
        }
        this.remainingCapacity -= 1;
        this.updatedAt = LocalDateTime.now();
    }

    // for overbooking testing
    public void decreaseCapacityWithoutValidation() {
        this.remainingCapacity -= 1;
        this.updatedAt = LocalDateTime.now();
    }

    public void increaseCapacity() {
        if (this.remainingCapacity >= this.totalCapacity) {
            throw new IllegalStateException("Remaining capacity cannot exceed total capacity");
        }
        this.remainingCapacity += 1;
        this.updatedAt = LocalDateTime.now();
    }

    private void validateCapacity(int totalCapacity) {
        if (totalCapacity <= 0) {
            throw new IllegalArgumentException("Total capacity must be greater than zero");
        }
    }

    private void validatePeriod(LocalDateTime startAt, LocalDateTime endAt) {
        if (startAt == null || endAt == null) {
            throw new IllegalArgumentException("Start time and end time are required");
        }

        if (!startAt.isBefore(endAt)) {
            throw new IllegalArgumentException("Start time must be before end time");
        }
    }
}