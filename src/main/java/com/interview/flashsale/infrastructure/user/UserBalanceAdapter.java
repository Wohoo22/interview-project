package com.interview.flashsale.infrastructure.user;

import com.interview.auth.domain.User;
import com.interview.auth.domain.UserRepository;
import com.interview.flashsale.domain.UserBalancePort;
import com.interview.shared.exception.FlashSaleException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Adapter — anti-corruption layer between the flashsale and auth contexts.
 * The flashsale domain depends only on {@link UserBalancePort}; this adapter
 * translates the call into auth-domain operations without leaking auth internals.
 */
@Component
@RequiredArgsConstructor
public class UserBalanceAdapter implements UserBalancePort {

    private final UserRepository userRepository;

    @Override
    @Transactional
    public void deductBalance(Long userId, BigDecimal amount) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new FlashSaleException("User not found"));
        user.deductBalance(amount); // domain method — throws if insufficient
        userRepository.save(user);
    }
}
