package com.interview.flashsale.domain;

import java.math.BigDecimal;

/**
 * Port (outbound) — cross-context anti-corruption layer for user balance.
 *
 * The flash sale domain knows nothing about the auth context internals;
 * it only knows that someone can deduct a balance from a user.
 */
public interface UserBalancePort {
    /** Deducts the amount from the user's balance. Throws if balance is insufficient. */
    void deductBalance(Long userId, BigDecimal amount);
}
