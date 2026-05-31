package io.reservation.system.infra.redis;

import io.reservation.system.support.ReservationProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedisStockRollbackFailureServiceTest {

    @Mock
    private RedisStockRollbackFailureRepository repository;

    @Mock
    private RedisLuaStockService redisLuaStockService;

    private final ReservationProperties reservationProperties = new ReservationProperties(
            new ReservationProperties.Strategy("pessimistic"),
            new ReservationProperties.Lock(
                    new ReservationProperties.Optimistic(3, 50),
                    new ReservationProperties.Pessimistic(3000)
            ),
            new ReservationProperties.Redis(
                    3600,
                    new ReservationProperties.RollbackRetry(true, 1000, 1000, 3, 50)
            )
    );

    private RedisStockRollbackFailureService service;

    @BeforeEach
    void setUp() {
        service = new RedisStockRollbackFailureService(
                repository,
                redisLuaStockService,
                reservationProperties
        );
    }

    @Test
    void recordFailure_savesPendingRollbackFailure() {
        RuntimeException reservationException = new RuntimeException("reservation failed");
        RuntimeException rollbackException = new RuntimeException("redis failed");

        service.recordFailure(1L, 2L, reservationException, rollbackException);

        ArgumentCaptor<RedisStockRollbackFailure> captor =
                ArgumentCaptor.forClass(RedisStockRollbackFailure.class);
        verify(repository).save(captor.capture());

        RedisStockRollbackFailure failure = captor.getValue();
        assertThat(failure.getSlotId()).isEqualTo(1L);
        assertThat(failure.getUserId()).isEqualTo(2L);
        assertThat(failure.getStatus()).isEqualTo(RedisStockRollbackStatus.PENDING);
        assertThat(failure.getAttemptCount()).isZero();
        assertThat(failure.getReason()).contains("reservationException=RuntimeException");
        assertThat(failure.getReason()).contains("rollbackException=RuntimeException");
    }

    @Test
    void retryPendingFailures_marksFailureCompletedWhenRedisRollbackSucceeds() {
        RedisStockRollbackFailure failure = RedisStockRollbackFailure.create(1L, 2L, "redis failed");
        when(repository.findByStatusAndAttemptCountLessThanOrderByCreatedAtAsc(
                eq(RedisStockRollbackStatus.PENDING),
                eq(3),
                any(Pageable.class)
        )).thenReturn(List.of(failure));

        service.retryPendingFailures();

        verify(redisLuaStockService).increaseStock(1L);
        assertThat(failure.getStatus()).isEqualTo(RedisStockRollbackStatus.COMPLETED);
    }

    @Test
    void retryPendingFailures_marksFailureFailedWhenMaxAttemptsIsReached() {
        ReservationProperties properties = new ReservationProperties(
                new ReservationProperties.Strategy("pessimistic"),
                new ReservationProperties.Lock(
                        new ReservationProperties.Optimistic(3, 50),
                        new ReservationProperties.Pessimistic(3000)
                ),
                new ReservationProperties.Redis(
                        3600,
                        new ReservationProperties.RollbackRetry(true, 1000, 1000, 1, 50)
                )
        );
        RedisStockRollbackFailureService retryService =
                new RedisStockRollbackFailureService(repository, redisLuaStockService, properties);
        RedisStockRollbackFailure failure = RedisStockRollbackFailure.create(1L, 2L, "redis failed");

        when(repository.findByStatusAndAttemptCountLessThanOrderByCreatedAtAsc(
                eq(RedisStockRollbackStatus.PENDING),
                eq(1),
                any(Pageable.class)
        )).thenReturn(List.of(failure));
        doThrow(new RuntimeException("redis down")).when(redisLuaStockService).increaseStock(1L);

        retryService.retryPendingFailures();

        assertThat(failure.getAttemptCount()).isEqualTo(1);
        assertThat(failure.getStatus()).isEqualTo(RedisStockRollbackStatus.FAILED);
        assertThat(failure.getReason()).contains("redis down");
    }
}
