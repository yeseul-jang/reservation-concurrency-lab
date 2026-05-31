package io.reservation.system.infra.redis;

import io.reservation.system.support.ReservationProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class RedisLuaStockService {

    private static final String STOCK_KEY_PREFIX = "stock:";

    private static final String DECREASE_SCRIPT =
            "local stock = tonumber(redis.call('GET', KEYS[1])) " +
                    "if stock == nil then return -2 end " +
                    "if stock <= 0 then return -1 end " +
                    "redis.call('DECR', KEYS[1]) " +
                    "return stock - 1";

    private static final String INCREASE_SCRIPT =
            "redis.call('INCR', KEYS[1]) " +
                    "return 1";

    private final StringRedisTemplate stringRedisTemplate;
    private final ReservationProperties reservationProperties;

    public void initializeStock(Long slotId, int stock) {
        long ttlSeconds = reservationProperties.redis().stockTtlSeconds();
        stringRedisTemplate.opsForValue().set(
                stockKey(slotId),
                String.valueOf(stock),
                Duration.ofSeconds(ttlSeconds)
        );
        log.debug("Redis stock initialized. slotId={}, stock={}, ttlSeconds={}", slotId, stock, ttlSeconds);
    }

    public boolean decreaseStock(Long slotId) {
        Long result = stringRedisTemplate.execute(
                new DefaultRedisScript<>(DECREASE_SCRIPT, Long.class),
                List.of(stockKey(slotId))
        );

        if (result == null || result == -2L) {
            log.warn("Redis stock is not initialized. slotId={}", slotId);
            throw new IllegalStateException("Redis stock not initialized. slotId=" + slotId);
        }

        return result >= 0;
    }

    public void increaseStock(Long slotId) {
        stringRedisTemplate.execute(
                new DefaultRedisScript<>(INCREASE_SCRIPT, Long.class),
                List.of(stockKey(slotId))
        );
    }

    public Long getStock(Long slotId) {
        String value = stringRedisTemplate.opsForValue().get(stockKey(slotId));
        return value == null ? null : Long.parseLong(value);
    }

    private String stockKey(Long slotId) {
        return STOCK_KEY_PREFIX + slotId;
    }
}
