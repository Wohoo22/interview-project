package com.interview.auth.domain;

import com.interview.shared.exception.FlashSaleException;
import jakarta.persistence.*;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Aggregate Root for the auth context.
 * Business rules about identity verification and balance live here,
 * keeping the application service as a thin orchestrator.
 */
@Entity
@Table(name = "users")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(unique = true)
    private String email;

    @Column(unique = true)
    private String phone;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "is_email_verified", nullable = false)
    @Builder.Default
    private boolean emailVerified = false;

    @Column(name = "is_phone_verified", nullable = false)
    @Builder.Default
    private boolean phoneVerified = false;

    @Column(nullable = false, precision = 19, scale = 4)
    @Builder.Default
    private BigDecimal balance = BigDecimal.ZERO;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    // ── Domain behaviour ──────────────────────────────────────────────────────

    /** Deducts the given amount from the user's balance. Throws if funds are insufficient. */
    public void deductBalance(BigDecimal amount) {
        if (this.balance.compareTo(amount) < 0) {
            throw new FlashSaleException("Insufficient balance");
        }
        this.balance = this.balance.subtract(amount);
    }

    /** Marks the corresponding channel (email or phone) as verified. */
    public void markVerified(Otp.OtpType type) {
        if (type == Otp.OtpType.EMAIL) {
            this.emailVerified = true;
        } else {
            this.phoneVerified = true;
        }
    }

    /** Returns true if the user has verified the given channel. */
    public boolean isVerifiedFor(Otp.OtpType type) {
        return type == Otp.OtpType.EMAIL ? this.emailVerified : this.phoneVerified;
    }
}
