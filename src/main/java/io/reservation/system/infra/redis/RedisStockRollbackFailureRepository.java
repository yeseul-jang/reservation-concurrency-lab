package io.reservation.system.infra.redis;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RedisStockRollbackFailureRepository extends JpaRepository<RedisStockRollbackFailure, Long> {

    List<RedisStockRollbackFailure> findByStatusAndAttemptCountLessThanOrderByCreatedAtAsc(
            RedisStockRollbackStatus status,
            int maxAttempts,
            Pageable pageable
    );
}
