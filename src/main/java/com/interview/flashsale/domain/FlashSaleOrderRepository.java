package com.interview.flashsale.domain;

import java.time.LocalDateTime;

/** Port — flash sale order persistence contract. */
public interface FlashSaleOrderRepository {
    boolean existsByUserIdAndCreatedAtBetween(Long userId, LocalDateTime startOfDay, LocalDateTime endOfDay);
    boolean existsByIdempotencyKey(String idempotencyKey);
    FlashSaleOrder save(FlashSaleOrder order);
}
