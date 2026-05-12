package com.interview.flashsale.infrastructure.stock;

import com.interview.flashsale.domain.StockManager;
import com.interview.shared.exception.FlashSaleException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Adapter — Redis-backed implementation of the StockManager port.
 * Uses an atomic Lua script so all instances share the same consistent counter.
 */
@Component
@RequiredArgsConstructor
public class RedisStockManager implements StockManager {

    // Returns remaining after decrement, -1 if sold out, -2 if key not present
    private static final String DECREMENT_STOCK_SCRIPT =
            "local stock = redis.call('GET', KEYS[1]) " +
            "if stock == false then return -2 end " +
            "stock = tonumber(stock) " +
            "if stock <= 0 then return -1 end " +
            "return redis.call('DECRBY', KEYS[1], 1)";

    private final StringRedisTemplate redisTemplate;

    @Value("${app.flash-sale.stock-key-prefix}")
    private String stockKeyPrefix;

    @Value("${app.flash-sale.user-purchase-key-prefix}")
    private String userPurchaseKeyPrefix;

    @Override
    public void initializeIfAbsent(Long itemId, int remaining) {
        redisTemplate.opsForValue().setIfAbsent(
                stockKey(itemId), String.valueOf(remaining), 1, TimeUnit.DAYS);
    }

    @Override
    public void decrement(Long itemId, int currentRemaining) {
        initializeIfAbsent(itemId, currentRemaining);

        DefaultRedisScript<Long> script = new DefaultRedisScript<>(DECREMENT_STOCK_SCRIPT, Long.class);
        Long result = redisTemplate.execute(script, List.of(stockKey(itemId)));

        if (result == null || result == -1) {
            throw new FlashSaleException("Sorry, this item is sold out");
        }
        if (result == -2) {
            // Key evicted between setIfAbsent and execute — re-initialise and retry once
            redisTemplate.opsForValue().set(stockKey(itemId), String.valueOf(currentRemaining), 1, TimeUnit.DAYS);
            result = redisTemplate.execute(script, List.of(stockKey(itemId)));
            if (result == null || result < 0) {
                throw new FlashSaleException("Sorry, this item is sold out");
            }
        }
    }

    @Override
    public void increment(Long itemId) {
        redisTemplate.opsForValue().increment(stockKey(itemId));
    }

    @Override
    public void markUserPurchasedToday(Long userId) {
        String key = userPurchaseKeyPrefix + userId + ":" + LocalDate.now();
        redisTemplate.opsForValue().set(key, "1", 86400, TimeUnit.SECONDS);
    }

    private String stockKey(Long itemId) {
        return stockKeyPrefix + itemId;
    }
}
