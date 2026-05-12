package com.interview.flashsale.infrastructure.stock;

import com.interview.shared.exception.FlashSaleException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("RedisStockManager Tests")
class RedisStockManagerTest {

    @Mock private StringRedisTemplate redisTemplate;
    @Mock private ValueOperations<String, String> valueOps;

    @InjectMocks
    private RedisStockManager stockManager;

    private static final Long ITEM_ID = 1L;
    private static final String STOCK_PREFIX = "flash:stock:";
    private static final String USER_PURCHASE_PREFIX = "flash:user:purchase:";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(stockManager, "stockKeyPrefix", STOCK_PREFIX);
        ReflectionTestUtils.setField(stockManager, "userPurchaseKeyPrefix", USER_PURCHASE_PREFIX);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOps);
    }

    @Test
    @DisplayName("initializeIfAbsent: sets stock key if not present")
    void initializeIfAbsent_setsKey() {
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any())).thenReturn(true);

        stockManager.initializeIfAbsent(ITEM_ID, 100);

        verify(valueOps).setIfAbsent(
                eq(STOCK_PREFIX + ITEM_ID), eq("100"), anyLong(), any());
    }

    @Test
    @DisplayName("increment: increments stock key in Redis")
    void increment_incrementsKey() {
        when(valueOps.increment(anyString())).thenReturn(11L);

        stockManager.increment(ITEM_ID);

        verify(valueOps).increment(STOCK_PREFIX + ITEM_ID);
    }

    @Test
    @DisplayName("decrement: throws FlashSaleException when script returns -1 (sold out)")
    void decrement_soldOut() {
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any())).thenReturn(false);
        when(redisTemplate.execute(any(DefaultRedisScript.class), anyList())).thenReturn(-1L);

        assertThatThrownBy(() -> stockManager.decrement(ITEM_ID, 10))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("sold out");
    }

    @Test
    @DisplayName("decrement: succeeds when script returns remaining > 0")
    void decrement_success() {
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any())).thenReturn(false);
        when(redisTemplate.execute(any(DefaultRedisScript.class), anyList())).thenReturn(9L);

        assertThatCode(() -> stockManager.decrement(ITEM_ID, 10))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("decrement: re-initializes key when script returns -2 (key evicted)")
    void decrement_keyEvicted_reinitializes() {
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any())).thenReturn(false);
        // First execute returns -2 (key gone), second returns 9 (success after reinit)
        when(redisTemplate.execute(any(DefaultRedisScript.class), anyList()))
                .thenReturn(-2L)
                .thenReturn(9L);

        assertThatCode(() -> stockManager.decrement(ITEM_ID, 10))
                .doesNotThrowAnyException();

        // Verify key was re-set
        verify(valueOps).set(eq(STOCK_PREFIX + ITEM_ID), eq("10"), anyLong(), any());
    }

    @Test
    @DisplayName("decrement: throws when key re-initialized but still sold out")
    void decrement_keyEvicted_stillSoldOut() {
        when(valueOps.setIfAbsent(anyString(), anyString(), anyLong(), any())).thenReturn(false);
        when(redisTemplate.execute(any(DefaultRedisScript.class), anyList()))
                .thenReturn(-2L)
                .thenReturn(-1L); // sold out after reinit

        assertThatThrownBy(() -> stockManager.decrement(ITEM_ID, 10))
                .isInstanceOf(FlashSaleException.class)
                .hasMessageContaining("sold out");
    }

    @Test
    @DisplayName("markUserPurchasedToday: sets user purchase flag in Redis with 1-day TTL")
    void markUserPurchasedToday() {
        Long userId = 42L;

        stockManager.markUserPurchasedToday(userId);

        verify(valueOps).set(
                argThat(key -> key.startsWith(USER_PURCHASE_PREFIX + userId + ":")),
                eq("1"),
                eq(86400L),
                any()
        );
    }
}
