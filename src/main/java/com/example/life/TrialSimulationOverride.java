package com.example.life;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Isolated entity for temporary administrative entitlement overrides.
 * Strictly decoupled from real subscription, billing, and trial records.
 */
@Entity
@Table(name = "trial_simulation_overrides", indexes = {
    @Index(name = "idx_trial_override_user", columnList = "user_id, active"),
    @Index(name = "idx_trial_override_email", columnList = "user_email, active")
})
public class TrialSimulationOverride {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "user_email", nullable = false)
    private String userEmail;

    @Column(name = "override_type", nullable = false, length = 64)
    private String overrideType = "TRIAL_EXPIRED";

    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "activated_by", nullable = false)
    private String activatedBy;

    @Column(name = "activated_at", nullable = false)
    private LocalDateTime activatedAt;

    @Column(name = "expires_at")
    private LocalDateTime expiresAt;

    @Column(name = "reason", length = 512)
    private String reason;

    @Column(name = "deactivated_at")
    private LocalDateTime deactivatedAt;

    @Column(name = "deactivated_by")
    private String deactivatedBy;

    public TrialSimulationOverride() {}

    public TrialSimulationOverride(Long userId, String userEmail, String overrideType, 
                                   String activatedBy, LocalDateTime activatedAt, 
                                   LocalDateTime expiresAt, String reason) {
        this.userId = userId;
        this.userEmail = userEmail;
        this.overrideType = overrideType != null ? overrideType : "TRIAL_EXPIRED";
        this.active = true;
        this.activatedBy = activatedBy;
        this.activatedAt = activatedAt != null ? activatedAt : LocalDateTime.now();
        this.expiresAt = expiresAt;
        this.reason = reason;
    }

    public boolean isExpired() {
        return expiresAt != null && LocalDateTime.now().isAfter(expiresAt);
    }

    // --- GETTERS & SETTERS ---
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }

    public String getOverrideType() { return overrideType; }
    public void setOverrideType(String overrideType) { this.overrideType = overrideType; }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public String getActivatedBy() { return activatedBy; }
    public void setActivatedBy(String activatedBy) { this.activatedBy = activatedBy; }

    public LocalDateTime getActivatedAt() { return activatedAt; }
    public void setActivatedAt(LocalDateTime activatedAt) { this.activatedAt = activatedAt; }

    public LocalDateTime getExpiresAt() { return expiresAt; }
    public void setExpiresAt(LocalDateTime expiresAt) { this.expiresAt = expiresAt; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public LocalDateTime getDeactivatedAt() { return deactivatedAt; }
    public void setDeactivatedAt(LocalDateTime deactivatedAt) { this.deactivatedAt = deactivatedAt; }

    public String getDeactivatedBy() { return deactivatedBy; }
    public void setDeactivatedBy(String deactivatedBy) { this.deactivatedBy = deactivatedBy; }
}
