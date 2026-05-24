package io.reservation.system.infra.redis;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RedisStockService {
    private static final String STOCK_KEY_PREFIX = "slot:stock";

    private final StringRedisTemplate stringRedisTemplate;

    public void initializeStock(Long slotId, int stock){
        stringRedisTemplate.opsForValue().set(stockKey(slotId), String.valueOf(stock));
    }

    public boolean decreaseStock(Long slotId){
        Long remainingStock = stringRedisTemplate.opsForValue().decrement(stockKey(slotId));

        if(remainingStock == null){
            throw new IllegalStateException("Redis stock not initialized. slotid ="+slotId);
        }

        if(remainingStock < 0) {
            stringRedisTemplate.opsForValue().increment(stockKey(slotId));
            return false;
        }

        return true;
    }
    public void increaseStock(Long slotId) {
        stringRedisTemplate.opsForValue().increment(stockKey(slotId));
    }
    public Long getStock(Long slotId){
        String value = stringRedisTemplate.opsForValue().get(stockKey(slotId));
        return value == null ? null:Long.parseLong(value);
    }

    private String stockKey(Long slotId){
        return STOCK_KEY_PREFIX + slotId;
    }

}

