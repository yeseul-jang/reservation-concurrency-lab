package io.reservation.system.support;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "reservation")
public record ReservationProperties(
        Strategy strategy,
        Lock lock,
        Redis redis
) {

    public record Strategy(
            String defaultStrategy
    ) {
    }

    public record Lock(
            Optimistic optimistic,
            Pessimistic pessimistic
    ) {
    }

    public record Optimistic(
            int maxRetry,
            long retryDelayMs
    ) {
    }

    public record Pessimistic(
            long timeoutMs
    ) {
    }

    public record Redis(
            long stockTtlSeconds,
            RollbackRetry rollbackRetry
    ) {
    }

    public record RollbackRetry(
            boolean enabled,
            long initialDelayMs,
            long fixedDelayMs,
            int maxAttempts,
            int batchSize
    ) {
    }
}
