package io.reservation.system.infra.redis;

import io.reservation.system.support.ReservationProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class RedisStockRollbackFailureService {

    private final RedisStockRollbackFailureRepository repository;
    private final RedisLuaStockService redisLuaStockService;
    private final ReservationProperties reservationProperties;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(
            Long slotId,
            Long userId,
            RuntimeException reservationException,
            RuntimeException rollbackException
    ) {
        RedisStockRollbackFailure failure = RedisStockRollbackFailure.create(
                slotId,
                userId,
                reason(reservationException, rollbackException)
        );
        repository.save(failure);

        log.error(
                "Redis stock rollback failure recorded. id={}, slotId={}, userId={}",
                failure.getId(),
                slotId,
                userId
        );
    }

    @Scheduled(
            fixedDelayString = "${reservation.redis.rollback-retry.fixed-delay-ms}",
            initialDelayString = "${reservation.redis.rollback-retry.initial-delay-ms}"
    )
    @Transactional
    public void retryPendingFailures() {
        ReservationProperties.RollbackRetry retry = reservationProperties.redis().rollbackRetry();
        if (!retry.enabled()) {
            return;
        }

        List<RedisStockRollbackFailure> failures =
                repository.findByStatusAndAttemptCountLessThanOrderByCreatedAtAsc(
                        RedisStockRollbackStatus.PENDING,
                        retry.maxAttempts(),
                        PageRequest.of(0, retry.batchSize())
                );

        for (RedisStockRollbackFailure failure : failures) {
            retry(failure, retry.maxAttempts());
        }
    }

    private void retry(RedisStockRollbackFailure failure, int maxAttempts) {
        try {
            redisLuaStockService.increaseStock(failure.getSlotId());
            failure.markCompleted();
            log.info(
                    "Redis stock rollback retry completed. id={}, slotId={}, userId={}",
                    failure.getId(),
                    failure.getSlotId(),
                    failure.getUserId()
            );
        } catch (RuntimeException e) {
            failure.markRetryFailed(e.getClass().getSimpleName() + ": " + e.getMessage(), maxAttempts);
            log.warn(
                    "Redis stock rollback retry failed. id={}, slotId={}, userId={}, attemptCount={}, status={}",
                    failure.getId(),
                    failure.getSlotId(),
                    failure.getUserId(),
                    failure.getAttemptCount(),
                    failure.getStatus(),
                    e
            );
        }
    }

    private String reason(RuntimeException reservationException, RuntimeException rollbackException) {
        return "reservationException=" + reservationException.getClass().getSimpleName()
                + ": " + reservationException.getMessage()
                + ", rollbackException=" + rollbackException.getClass().getSimpleName()
                + ": " + rollbackException.getMessage();
    }
}
