package com.interview.auth.infrastructure.persistence;

import com.interview.auth.domain.Otp;
import com.interview.auth.domain.OtpRepository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

/**
 * Adapter — Spring Data JPA implements the domain port OtpRepository.
 */
public interface JpaOtpRepository extends JpaRepository<Otp, Long>, OtpRepository {

    @Override
    @Query("SELECT o FROM Otp o WHERE o.user.id = :userId AND o.otpType = :type " +
           "AND o.used = false AND o.expiresAt > :now ORDER BY o.createdAt DESC LIMIT 1")
    Optional<Otp> findLatestValidOtp(@Param("userId") Long userId,
                                     @Param("type") Otp.OtpType type,
                                     @Param("now") LocalDateTime now);

    @Override
    @Modifying
    @Query("UPDATE Otp o SET o.used = true WHERE o.user.id = :userId AND o.otpType = :type AND o.used = false")
    void invalidatePreviousOtps(@Param("userId") Long userId, @Param("type") Otp.OtpType type);
}
