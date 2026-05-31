package io.reservation.system.infra.redis;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Entity
@Table(name = "redis_stock_rollback_failures")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RedisStockRollbackFailure {

    private static final int MAX_REASON_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long slotId;

    @Column(nullable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RedisStockRollbackStatus status;

    @Column(nullable = false)
    private int attemptCount;

    @Column(nullable = false, length = MAX_REASON_LENGTH)
    private String reason;

    private LocalDateTime lastAttemptAt;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    private LocalDateTime updatedAt;

    private RedisStockRollbackFailure(Long slotId, Long userId, String reason) {
        this.slotId = slotId;
        this.userId = userId;
        this.status = RedisStockRollbackStatus.PENDING;
        this.attemptCount = 0;
        this.reason = truncate(reason);
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public static RedisStockRollbackFailure create(Long slotId, Long userId, String reason) {
        return new RedisStockRollbackFailure(slotId, userId, reason);
    }

    public void markCompleted() {
        this.status = RedisStockRollbackStatus.COMPLETED;
        this.lastAttemptAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    public void markRetryFailed(String reason, int maxAttempts) {
        this.attemptCount += 1;
        this.reason = truncate(reason);
        this.lastAttemptAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();

        if (this.attemptCount >= maxAttempts) {
            this.status = RedisStockRollbackStatus.FAILED;
        }
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        if (value.length() <= MAX_REASON_LENGTH) {
            return value;
        }
        return value.substring(0, MAX_REASON_LENGTH);
    }
}
