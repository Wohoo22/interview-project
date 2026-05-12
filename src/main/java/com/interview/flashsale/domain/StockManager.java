package com.interview.flashsale.domain;

/**
 * Port (outbound) — stock management contract.
 *
 * Open/Closed: the domain is closed to modification — swapping from Redis to
 * another in-memory store only requires a new implementation of this interface.
 */
public interface StockManager {
    /** Initialises the stock counter in the cache if not already present. */
    void initializeIfAbsent(Long itemId, int remaining);
    /** Atomically decrements stock. Throws {@link com.interview.shared.exception.FlashSaleException} if sold out. */
    void decrement(Long itemId, int currentRemaining);
    /** Rolls back a previous decrement (called when DB guard rejects the purchase). */
    void increment(Long itemId);
    /** Records that the user has already purchased today (fast-path cache). */
    void markUserPurchasedToday(Long userId);
}
