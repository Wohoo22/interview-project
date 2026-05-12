package com.interview.auth.infrastructure.persistence;

import com.interview.auth.domain.User;
import com.interview.auth.domain.UserRepository;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Adapter — Spring Data JPA implements the domain port UserRepository.
 * The application service depends on UserRepository (domain), not this class.
 */
public interface JpaUserRepository extends JpaRepository<User, Long>, UserRepository {
}
