package com.interview.flashsale.domain;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "flash_sale_sessions")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class FlashSaleSession {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time", nullable = false)
    private LocalDateTime endTime;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private SessionStatus status = SessionStatus.ACTIVE;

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

    /** Returns true if this session is currently open for purchases. */
    public boolean isCurrentlyActive(LocalDateTime now) {
        return status == SessionStatus.ACTIVE
                && !now.isBefore(startTime)
                && now.isBefore(endTime);
    }

    public enum SessionStatus {
        ACTIVE, INACTIVE
    }
}
