package io.reservation.system.domain.reservation;

import io.reservation.system.domain.slot.Slot;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Entity
@Table(
        name = "reservations",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_slot_user",
                        columnNames = {"slot_id", "user_id"}
                )
        } // prevent duplicate bookings for the same user at the database level
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JoinColumn(name = "slot_id", nullable = false)
    @ManyToOne(fetch = FetchType.LAZY)
    private Slot slot;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReservationStatus status;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    private Reservation(
            Slot slot,
            Long userId
    ) {
        this.slot = slot;
        this.userId = userId;
        this.status = ReservationStatus.RESERVED;
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public static Reservation create(
            Slot slot,
            Long userId
    ) {
        return new Reservation(slot, userId);
    }

    public void cancel() {
        this.status = ReservationStatus.CANCELED;
        this.updatedAt = LocalDateTime.now();
    }
}
