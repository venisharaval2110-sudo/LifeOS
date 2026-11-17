package com.example.life;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.util.List;
import java.util.ArrayList;
import java.time.LocalDateTime;

@Entity
@Table(name = "users") 
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    private String name;

    @Column(name = "first_name")
    private String firstName;

    @Column(name = "last_name")
    private String lastName;

    @Column(name = "job_title")
    private String jobTitle;

    @Column(name = "phone_number")
    private String phoneNumber;

    @Column(name = "profile_image_path")
    private String profileImagePath;

    @Column(nullable = false)
    private String role = "ROLE_USER"; 

    @Column(name = "admin_password")
    private String adminPassword; 

    @Column(nullable = false)
    private boolean locked = false;
    
    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "reset_requested", nullable = false)
    private boolean resetRequested = false;

    @OneToMany(mappedBy = "user", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Note> notes = new ArrayList<>();

    // ==========================================
    // PHASE 2: RAZORPAY SAAS UPGRADES
    // ==========================================

    @Enumerated(EnumType.STRING)
    @Column(name = "subscription_tier", nullable = false)
    private SubscriptionTier subscriptionTier = SubscriptionTier.FREE; 

    @Column(name = "trial_expiration_date")
    private LocalDateTime trialExpirationDate = LocalDateTime.now().plusDays(7);

    @Column(name = "razorpay_payment_id")
    private String razorpayPaymentId; 

    @Column(name = "billing_active", columnDefinition = "boolean default false")
    private Boolean billingActive = false; 

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "workspace_id")
    private Workspace workspace;

    // ==========================================
    // PHASE 3: DEAD MAN'S SWITCH (LEGACY PROTOCOL)
    // ==========================================

    @Column(name = "failsafe_enabled", columnDefinition = "boolean default false")
    private boolean failsafeEnabled = false; // Opt-in toggle (Defaults to OFF)

    @Column(name = "heir_email")
    private String heirEmail; // Designated recipient for emergency access

    @Column(name = "trigger_days")
    private Integer triggerDays; // Custom countdown limit (e.g. 30, 90, 365 days)

    @Column(name = "last_active_date")
    private LocalDateTime lastActiveDate; // Heartbeat tracker (Updates on login/activity)

    @Column(name = "vault_password")
    private String vaultPassword;

    @Column(name = "custom_duress_key_hash")
    private String customDuressKeyHash;

    public User() {}

    // --- GETTERS AND SETTERS ---
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getFirstName() { 
        if (firstName != null && !firstName.trim().isEmpty()) {
            return firstName.trim();
        }
        if (name != null && !name.trim().isEmpty()) {
            return name.trim().split("\\s+", 2)[0];
        }
        return null; 
    }
    public void setFirstName(String firstName) { this.firstName = firstName; }
    public String getLastName() { return lastName; }
    public void setLastName(String lastName) { this.lastName = lastName; }
    public String getFullName() {
        if (firstName != null && !firstName.trim().isEmpty()) {
            return (lastName != null && !lastName.trim().isEmpty()) ? (firstName.trim() + " " + lastName.trim()) : firstName.trim();
        }
        if (name != null && !name.trim().isEmpty()) return name.trim();
        return email;
    }
    public String getJobTitle() { return jobTitle; }
    public void setJobTitle(String jobTitle) { this.jobTitle = jobTitle; }
    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }
    public String getProfileImagePath() { return profileImagePath; }
    public void setProfileImagePath(String profileImagePath) { this.profileImagePath = profileImagePath; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getAdminPassword() { return adminPassword; }
    public void setAdminPassword(String adminPassword) { this.adminPassword = adminPassword; }
    public boolean isLocked() { return locked; }
    public void setLocked(boolean locked) { this.locked = locked; }
    public String getStatus() { return (locked || !active) ? "FROZEN" : "ACTIVE"; }
    public void setStatus(String status) {
        if ("FROZEN".equalsIgnoreCase(status)) {
            this.locked = true;
        } else if ("ACTIVE".equalsIgnoreCase(status)) {
            this.locked = false;
            this.active = true;
        }
    }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public boolean isResetRequested() { return resetRequested; }
    public void setResetRequested(boolean resetRequested) { this.resetRequested = resetRequested; }
    public List<Note> getNotes() { return notes; }
    public void setNotes(List<Note> notes) { this.notes = notes; }

    public SubscriptionTier getSubscriptionTier() { return subscriptionTier; }
    public void setSubscriptionTier(SubscriptionTier subscriptionTier) { this.subscriptionTier = subscriptionTier; }

    public LocalDateTime getTrialExpirationDate() { return trialExpirationDate; }
    public void setTrialExpirationDate(LocalDateTime trialExpirationDate) { this.trialExpirationDate = trialExpirationDate; }

    public boolean isTrialActive() {
        if (subscriptionTier != null && subscriptionTier != SubscriptionTier.FREE && subscriptionTier != SubscriptionTier.FREE_OPERATOR) {
            return false;
        }
        if (id != null && TrialOverrideService.isTrialExpiredSimulatedStatic(id)) {
            return false;
        }
        return trialExpirationDate != null && LocalDateTime.now().isBefore(trialExpirationDate);
    }

    public boolean isTrialExpired() {
        if (id != null && TrialOverrideService.isTrialExpiredSimulatedStatic(id)) {
            return true;
        }
        return trialExpirationDate != null && !LocalDateTime.now().isBefore(trialExpirationDate);
    }

    public long getTrialDaysRemaining() {
        if (id != null && TrialOverrideService.isTrialExpiredSimulatedStatic(id)) {
            return 0L;
        }
        if (trialExpirationDate == null) return 0L;
        long days = java.time.Duration.between(LocalDateTime.now(), trialExpirationDate).toDays();
        return Math.max(0L, days);
    }

    public boolean isTrialSimulationActive() {
        return id != null && TrialOverrideService.isTrialExpiredSimulatedStatic(id);
    }

    public boolean hasPremiumAccess(SubscriptionTier requiredTier) {
        if (requiredTier == null || requiredTier == SubscriptionTier.FREE || requiredTier == SubscriptionTier.FREE_OPERATOR) {
            return true;
        }
        if (isTrialActive()) {
            return true;
        }
        if (subscriptionTier == null) {
            return false;
        }
        return subscriptionTier.meetsRequirement(requiredTier);
    }

    public boolean hasPremiumAccess(String requiredTierName) {
        if (requiredTierName == null || requiredTierName.isBlank()) return true;
        try {
            SubscriptionTier tier = SubscriptionTier.valueOf(requiredTierName.trim().toUpperCase());
            return hasPremiumAccess(tier);
        } catch (Exception e) {
            return false;
        }
    }
    
    public String getRazorpayPaymentId() { return razorpayPaymentId; }
    public void setRazorpayPaymentId(String razorpayPaymentId) { this.razorpayPaymentId = razorpayPaymentId; }
    
    public Boolean getBillingActive() { return billingActive; }
    public void setBillingActive(Boolean billingActive) { this.billingActive = billingActive; }
    public boolean isBillingActive() { return Boolean.TRUE.equals(billingActive); }
    
    public Workspace getWorkspace() { return workspace; }
    public void setWorkspace(Workspace workspace) { this.workspace = workspace; }

    // --- DEAD MAN'S SWITCH GETTERS AND SETTERS ---
    public boolean isPaidCommander() {
        return subscriptionTier != null && subscriptionTier.meetsRequirement(SubscriptionTier.COMMANDER);
    }

    public boolean isPaidProCommander() {
        return subscriptionTier != null && subscriptionTier.meetsRequirement(SubscriptionTier.PRO_COMMANDER);
    }

    public boolean hasDeadmanAccess() {
        return isPaidCommander();
    }

    public boolean hasProAccess() {
        return isPaidProCommander();
    }

    public boolean isFailsafeEnabled() { return failsafeEnabled; }
    public void setFailsafeEnabled(boolean failsafeEnabled) { this.failsafeEnabled = failsafeEnabled; }

    public String getHeirEmail() { return heirEmail; }
    public void setHeirEmail(String heirEmail) { this.heirEmail = heirEmail; }

    public Integer getTriggerDays() { return triggerDays; }
    public void setTriggerDays(Integer triggerDays) { this.triggerDays = triggerDays; }

    public LocalDateTime getLastActiveDate() { return lastActiveDate; }
    public void setLastActiveDate(LocalDateTime lastActiveDate) { this.lastActiveDate = lastActiveDate; }

    public String getVaultPassword() {
        if (vaultPassword != null && !vaultPassword.trim().isEmpty()) {
            return vaultPassword.trim();
        }
        if (password != null && !password.startsWith("$2a$") && !password.startsWith("$2b$") && !password.startsWith("$2y$")) {
            return password.trim();
        }
        return vaultPassword;
    }

    public void setVaultPassword(String vaultPassword) {
        this.vaultPassword = vaultPassword;
    }

    public String getCustomDuressKeyHash() {
        return customDuressKeyHash;
    }

    public void setCustomDuressKeyHash(String customDuressKeyHash) {
        this.customDuressKeyHash = customDuressKeyHash;
    }
}
