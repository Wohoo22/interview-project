package com.interview.auth.domain;

import java.util.Optional;

/**
 * Port (outbound) — defines what the auth domain needs from persistence.
 * Implemented by infrastructure (JpaUserRepository).
 * Application services depend on this interface, not on Spring Data directly.
 */
public interface UserRepository {
    Optional<User> findByEmail(String email);
    Optional<User> findByPhone(String phone);
    Optional<User> findById(Long id);
    boolean existsByEmail(String email);
    boolean existsByPhone(String phone);
    User save(User user);
}
