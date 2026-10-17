package com.example.life;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Centralized service managing isolated, temporary trial simulations and effective entitlements.
 * Guarantees zero modification to real database subscription columns.
 */
@Service
public class TrialOverrideService {

    private static TrialOverrideService instance;

    @Autowired
    private TrialSimulationOverrideRepository overrideRepo;

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private SecurityLogRepository securityLogRepo;

    @Value("${lifeos.admin.trial-lab.enabled:true}")
    private boolean labEnabled = true;

    @Value("${lifeos.admin.trial-lab.default-ttl-hours:24}")
    private int defaultTtlHours = 24;

    private final Map<Long, TrialSimulationOverride> activeOverridesCache = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        instance = this;
        syncCacheFromDb();
    }

    /**
     * Static accessor allowing User entity to consult active simulation state at runtime.
     */
    public static boolean isTrialExpiredSimulatedStatic(Long userId) {
        if (instance == null || !instance.isLabEnabled() || userId == null) {
            return false;
        }
        return instance.isTrialExpiredSimulated(userId);
    }

    public static TrialOverrideService getInstance() {
        return instance;
    }

    public boolean isLabEnabled() {
        return labEnabled;
    }

    public void setLabEnabled(boolean enabled) {
        this.labEnabled = enabled;
    }

    /**
     * Synchronizes in-memory active cache with database state.
     */
    public synchronized void syncCacheFromDb() {
        activeOverridesCache.clear();
        try {
            List<TrialSimulationOverride> activeList = overrideRepo.findAllByActiveTrue();
            LocalDateTime now = LocalDateTime.now();
            for (TrialSimulationOverride ov : activeList) {
                if (ov.isExpired()) {
                    ov.setActive(false);
                    ov.setDeactivatedAt(now);
                    ov.setDeactivatedBy("SYSTEM_TTL_EXPIRED");
                    overrideRepo.save(ov);
                } else {
                    activeOverridesCache.put(ov.getUserId(), ov);
                }
            }
        } catch (Exception e) {
            // Table might not exist yet before first hibernate schema check
        }
    }

    /**
     * Checks if trial expiration simulation is currently active for given user ID.
     */
    public boolean isTrialExpiredSimulated(Long userId) {
        if (!labEnabled || userId == null) {
            return false;
        }
        TrialSimulationOverride ov = activeOverridesCache.get(userId);
        if (ov == null) {
            return false;
        }
        if (ov.isExpired()) {
            // Lazy expiration
            deactivateExpiredOverride(ov);
            return false;
        }
        return ov.isActive() && "TRIAL_EXPIRED".equalsIgnoreCase(ov.getOverrideType());
    }

    @Transactional
    protected void deactivateExpiredOverride(TrialSimulationOverride ov) {
        ov.setActive(false);
        ov.setDeactivatedAt(LocalDateTime.now());
        ov.setDeactivatedBy("SYSTEM_TTL_EXPIRED");
        overrideRepo.save(ov);
        activeOverridesCache.remove(ov.getUserId());
    }

    public Optional<TrialSimulationOverride> getActiveOverride(Long userId) {
        if (userId == null) return Optional.empty();
        TrialSimulationOverride ov = activeOverridesCache.get(userId);
        if (ov != null && !ov.isExpired()) {
            return Optional.of(ov);
        }
        return overrideRepo.findByUserIdAndActiveTrue(userId)
                .filter(o -> !o.isExpired());
    }

    public List<TrialSimulationOverride> getAllActiveOverrides() {
        syncCacheFromDb();
        return new ArrayList<>(activeOverridesCache.values());
    }

    public List<TrialSimulationOverride> getRecentOverrideHistory() {
        try {
            return overrideRepo.findTop25ByOrderByActivatedAtDesc();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /**
     * Activates a temporary 7-day trial expiration simulation for target user.
     * Real database records remain 100% UNTOUCHED.
     */
    @Transactional
    public TrialSimulationOverride activateTrialExpiredSimulation(Long targetUserId, String adminEmail, String reason) {
        if (!labEnabled) {
            throw new IllegalStateException("Admin Trial Testing Lab is safely disabled in this environment.");
        }

        User targetUser = userRepo.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("Target operator ID not found: " + targetUserId));

        // Deactivate any existing active override for this user
        Optional<TrialSimulationOverride> existing = overrideRepo.findByUserIdAndActiveTrue(targetUserId);
        existing.ifPresent(o -> {
            o.setActive(false);
            o.setDeactivatedAt(LocalDateTime.now());
            o.setDeactivatedBy(adminEmail != null ? adminEmail : "ADMIN_REPLACE");
            overrideRepo.save(o);
        });

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expiresAt = now.plusHours(defaultTtlHours);

        TrialSimulationOverride override = new TrialSimulationOverride(
                targetUser.getId(),
                targetUser.getEmail(),
                "TRIAL_EXPIRED",
                adminEmail != null ? adminEmail : "ADMIN",
                now,
                expiresAt,
                reason != null && !reason.trim().isEmpty() ? reason.trim() : "Admin simulated 7-day free trial expiration"
        );

        TrialSimulationOverride saved = overrideRepo.save(override);
        activeOverridesCache.put(targetUserId, saved);

        // Security Audit Log
        securityLogRepo.save(new SecurityLog(
                "Admin [" + adminEmail + "] activated TRIAL_EXPIRED test simulation for operator: " + targetUser.getEmail() +
                        " (Real subscription & database records unchanged. Auto-expires in " + defaultTtlHours + "h)",
                "ALERT",
                targetUser
        ));

        return saved;
    }

    /**
     * Resets / deactivates simulation for target user, restoring real database entitlement state.
     */
    @Transactional
    public boolean resetSimulation(Long targetUserId, String adminEmail) {
        if (!labEnabled) {
            throw new IllegalStateException("Admin Trial Testing Lab is safely disabled in this environment.");
        }

        User targetUser = userRepo.findById(targetUserId)
                .orElseThrow(() -> new IllegalArgumentException("Target operator ID not found: " + targetUserId));

        Optional<TrialSimulationOverride> activeOv = overrideRepo.findByUserIdAndActiveTrue(targetUserId);
        boolean found = false;

        if (activeOv.isPresent()) {
            TrialSimulationOverride ov = activeOv.get();
            ov.setActive(false);
            ov.setDeactivatedAt(LocalDateTime.now());
            ov.setDeactivatedBy(adminEmail != null ? adminEmail : "ADMIN");
            overrideRepo.save(ov);
            found = true;
        }

        activeOverridesCache.remove(targetUserId);

        // Security Audit Log
        securityLogRepo.save(new SecurityLog(
                "Admin [" + adminEmail + "] reset trial simulation for operator: " + targetUser.getEmail() +
                        " - Restored real persisted subscription state.",
                "INFO",
                targetUser
        ));

        return found;
    }

    /**
     * Calculates full, accurate Effective Feature Access Report for inspection in Admin Lab.
     */
    public EffectiveEntitlementDto calculateEffectiveEntitlements(User user) {
        if (user == null) {
            return null;
        }

        EffectiveEntitlementDto report = new EffectiveEntitlementDto();
        report.setUserId(user.getId());
        report.setUserEmail(user.getEmail());
        report.setDisplayName(user.getFullName());

        SubscriptionTier actualTier = user.getSubscriptionTier() != null ? user.getSubscriptionTier() : SubscriptionTier.FREE_OPERATOR;
        report.setActualTier(actualTier);
        report.setRealTrialExpirationDate(user.getTrialExpirationDate());

        // Real trial calculation
        boolean realActive = user.getTrialExpirationDate() != null && LocalDateTime.now().isBefore(user.getTrialExpirationDate());
        report.setRealTrialActive(realActive);
        if (user.getTrialExpirationDate() != null) {
            long days = java.time.Duration.between(LocalDateTime.now(), user.getTrialExpirationDate()).toDays();
            report.setRealTrialDaysRemaining(Math.max(0L, days));
        } else {
            report.setRealTrialDaysRemaining(0L);
        }

        // Active simulation check
        boolean simActive = isTrialExpiredSimulated(user.getId());
        report.setTrialSimulationActive(simActive);

        if (simActive) {
            getActiveOverride(user.getId()).ifPresent(ov -> {
                report.setSimulationType(ov.getOverrideType());
                report.setSimulationActivatedAt(ov.getActivatedAt());
                report.setSimulationExpiresAt(ov.getExpiresAt());
                report.setSimulationActivatedBy(ov.getActivatedBy());
                report.setSimulationReason(ov.getReason());
            });
            report.setEffectiveTrialActive(false);
            report.setEffectiveTrialExpired(true);
            report.setEffectiveTrialDaysRemaining(0L);
            // In post-trial state, if user has no paid plan, effective tier is Free Operator
            report.setEffectiveTier(actualTier);
        } else {
            report.setEffectiveTrialActive(realActive);
            report.setEffectiveTrialExpired(!realActive);
            report.setEffectiveTrialDaysRemaining(report.getRealTrialDaysRemaining());
            report.setEffectiveTier(actualTier);
        }

        boolean hasCommander = user.hasPremiumAccess(SubscriptionTier.COMMANDER);
        boolean hasPro = user.hasPremiumAccess(SubscriptionTier.PRO_COMMANDER);

        // 1. Digital Vault Core
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "Digital Vault Core",
                "Storage & Encryption",
                "ALLOWED",
                "badge-allowed",
                hasPro ? "Unlimited storage & AES-256 vault encryption" : (hasCommander ? "10 GB storage with AES-256 vault encryption" : "100 MB free quota with AES-256 vault encryption"),
                hasPro ? "Pro Commander: Unlimited" : (hasCommander ? "Commander: 10 GB" : "Free Operator: 100 MB quota"),
                "/digital-vault (Enforced by DocumentService & storage quota)"
        ));

        // 2. File Uploads & Quota
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "File Uploads & Documents",
                "Storage & Documents",
                "ALLOWED",
                "badge-allowed",
                hasPro ? "All formats (documents, images, bills, archives, code)" : (hasCommander ? "All formats up to 10 GB" : "Standard docs & images up to 100 MB quota"),
                "Storage limit enforced on backend upload",
                "/uploadDocument (Enforces file size and remaining quota)"
        ));

        // 3. Automated Bill Scanning & OCR
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "Automated Bill Scanning & OCR",
                "Financial Intelligence",
                hasCommander ? "ALLOWED" : "RESTRICTED",
                hasCommander ? "badge-allowed" : "badge-restricted",
                hasCommander ? "Smart OCR engine processes uploaded receipts & invoices automatically" : "Blocked with HTTP 403 UPGRADE_REQUIRED (Commander plan required)",
                "Requires at least COMMANDER tier or active 7-day trial",
                "/api/scanner/bill, /uploadDocument?category=BILL"
        ));

        // 4. Bill & Expense Excel/CSV Export
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "Bill & Expense Excel/CSV Export",
                "Financial Intelligence",
                hasCommander ? "ALLOWED" : "RESTRICTED",
                hasCommander ? "badge-allowed" : "badge-restricted",
                hasCommander ? "Instant Excel spreadsheet export and CSV reports for all bills & receipts" : "Blocked (Commander plan required to export bills to Excel/CSV)",
                "Requires at least COMMANDER tier or active 7-day trial",
                "/exportBills"
        ));

        // 5. Credential Locker
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "Credential Locker",
                "Security & Keys",
                hasCommander ? "ALLOWED" : "LIMITED",
                hasCommander ? "badge-allowed" : "badge-limited",
                hasCommander ? "Unlimited password, API keys, and secret token slots" : "Basic Credential Locker (limited up to 5 keys)",
                hasCommander ? "Commander / Pro: Unlimited" : "Free Operator: 5 credentials",
                "/digital/secrets (Enforced by CredentialRepository limit)"
        ));

        // 6. Identity Matrix
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "Identity Matrix",
                "Identity & Privacy",
                hasCommander ? "ALLOWED" : "LIMITED",
                hasCommander ? "badge-allowed" : "badge-limited",
                hasCommander ? "Unlimited digital cards & encrypted identity personas" : "Basic Identity Matrix (limited up to 2 cards)",
                hasCommander ? "Commander / Pro: Unlimited" : "Free Operator: 2 identity cards",
                "/digital/identity (Enforced by IdentityCardRepository limit)"
        ));

        // 7. LifeOS Synapse Direct Vault Q&A
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "LifeOS Synapse Direct Vault Q&A",
                "Neural AI & Retrieval",
                hasCommander ? "ALLOWED" : "RESTRICTED",
                hasCommander ? "badge-allowed" : "badge-restricted",
                hasCommander ? "Direct semantic query & data retrieval of vault files, credentials, and records via Synapse AI" : "Limited to basic platform guidance (Vault Q&A requires Commander)",
                "Requires at least COMMANDER tier or active 7-day trial",
                "/blackbox, /api/nexus/chat"
        ));

        // 8. Pocket Lawyer AI Agent
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "Pocket Lawyer AI Agent",
                "Autonomous AI & Legal",
                hasPro ? "ALLOWED" : "RESTRICTED",
                hasPro ? "badge-allowed" : "badge-restricted",
                hasPro ? "Full contract auditing, clause-level risk classification, conversational chat" : "Blocked with HTTP 403 UPGRADE_REQUIRED (Pro Commander plan required)",
                "Requires PRO_COMMANDER tier or active 7-day trial",
                "/pocket-lawyer, /api/legal/analyze, /api/legal/chat"
        ));

        // 7. My Contracts (Persistent Library)
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "My Contracts (Contract Library)",
                "Autonomous AI & Legal",
                hasPro ? "ALLOWED" : "RESTRICTED",
                hasPro ? "badge-allowed" : "badge-restricted",
                hasPro ? "Search, filter, open, and review persistent audited agreements" : "Blocked with HTTP 403 UPGRADE_REQUIRED (Pro Commander plan required)",
                "Requires PRO_COMMANDER tier or active 7-day trial",
                "/api/legal/contracts, /api/lawyer/contracts"
        ));

        // 8. Custom Defense Letter Generator
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "Custom Defense Letter Generator",
                "Autonomous AI & Legal",
                hasPro ? "ALLOWED" : "RESTRICTED",
                hasPro ? "badge-allowed" : "badge-restricted",
                hasPro ? "AI generates tailored legal dispute, demand, and negotiation letters" : "Blocked with HTTP 403 UPGRADE_REQUIRED (Pro Commander plan required)",
                "Requires PRO_COMMANDER tier or active 7-day trial",
                "/api/legal/letter/generate, /api/lawyer/letter/generate"
        ));

        // 9. Advanced File-Level Audit Logs
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "Advanced Audit Logs",
                "Security & Governance",
                hasPro ? "ALLOWED" : "RESTRICTED",
                hasPro ? "badge-allowed" : "badge-restricted",
                hasPro ? "Granular file activity logs, access history, and forensic timelines" : "Blocked with HTTP 403 UPGRADE_REQUIRED (Pro Commander plan required)",
                "Requires PRO_COMMANDER tier or active 7-day trial",
                "/file-logs"
        ));

        // 10. Dead Man's Switch (Legacy Protocol)
        report.addFeature(new EffectiveEntitlementDto.FeatureEntitlementItem(
                "Dead Man's Switch (Legacy Protocol)",
                "Failsafe Governance",
                "ALLOWED",
                "badge-allowed",
                "Opt-in heartbeat timer and heir notification. (Safe simulated testing - destructive actions disabled)",
                "Available on all tiers (Opt-in toggle)",
                "/api/user/failsafe"
        ));

        return report;
    }
}
