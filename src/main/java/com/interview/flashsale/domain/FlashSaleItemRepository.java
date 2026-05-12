package com.interview.flashsale.domain;

import java.util.List;
import java.util.Optional;

/** Port — flash sale item persistence contract. */
public interface FlashSaleItemRepository {
    Optional<FlashSaleItem> findById(Long id);
    List<FlashSaleItem> findBySessionIds(List<Long> sessionIds);
    /** Atomically increments soldQuantity where soldQuantity < quantity. Returns rows updated (0 = sold out). */
    int incrementSoldQuantity(Long itemId);
}
