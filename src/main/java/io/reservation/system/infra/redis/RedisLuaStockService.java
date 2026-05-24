package io.reservation.system.infra.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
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

    public void initializeStock(Long slotId, int stock) {
        stringRedisTemplate.opsForValue().set(stockKey(slotId), String.valueOf(stock));
    }

    public boolean decreaseStock(Long slotId) {
        Long result = stringRedisTemplate.execute(
                new DefaultRedisScript<>(DECREASE_SCRIPT, Long.class),
                List.of(stockKey(slotId))
        );

        if (result == null || result == -2L) {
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