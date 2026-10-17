package com.example.life;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class EffectiveEntitlementDto {

    private Long userId;
    private String userEmail;
    private String displayName;
    private SubscriptionTier actualTier;
    private SubscriptionTier effectiveTier;
    private boolean trialSimulationActive;
    private String simulationType;
    private LocalDateTime simulationActivatedAt;
    private LocalDateTime simulationExpiresAt;
    private String simulationActivatedBy;
    private String simulationReason;

    private boolean realTrialActive;
    private boolean effectiveTrialActive;
    private boolean effectiveTrialExpired;
    private long realTrialDaysRemaining;
    private long effectiveTrialDaysRemaining;
    private LocalDateTime realTrialExpirationDate;

    private List<FeatureEntitlementItem> features = new ArrayList<>();

    public EffectiveEntitlementDto() {}

    public static class FeatureEntitlementItem {
        private String featureName;
        private String category;
        private String effectiveStatus; // ALLOWED, LIMITED, RESTRICTED
        private String statusBadgeClass; // badge-success, badge-warning, badge-danger
        private String expectedBehavior;
        private String entitlementRule;
        private String verifiedEndpoint;

        public FeatureEntitlementItem(String featureName, String category, String effectiveStatus, 
                                      String statusBadgeClass, String expectedBehavior, 
                                      String entitlementRule, String verifiedEndpoint) {
            this.featureName = featureName;
            this.category = category;
            this.effectiveStatus = effectiveStatus;
            this.statusBadgeClass = statusBadgeClass;
            this.expectedBehavior = expectedBehavior;
            this.entitlementRule = entitlementRule;
            this.verifiedEndpoint = verifiedEndpoint;
        }

        public String getFeatureName() { return featureName; }
        public String getCategory() { return category; }
        public String getEffectiveStatus() { return effectiveStatus; }
        public String getStatusBadgeClass() { return statusBadgeClass; }
        public String getExpectedBehavior() { return expectedBehavior; }
        public String getEntitlementRule() { return entitlementRule; }
        public String getVerifiedEndpoint() { return verifiedEndpoint; }
    }

    // --- GETTERS AND SETTERS ---
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public String getUserEmail() { return userEmail; }
    public void setUserEmail(String userEmail) { this.userEmail = userEmail; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public SubscriptionTier getActualTier() { return actualTier; }
    public void setActualTier(SubscriptionTier actualTier) { this.actualTier = actualTier; }

    public SubscriptionTier getEffectiveTier() { return effectiveTier; }
    public void setEffectiveTier(SubscriptionTier effectiveTier) { this.effectiveTier = effectiveTier; }

    public boolean isTrialSimulationActive() { return trialSimulationActive; }
    public void setTrialSimulationActive(boolean trialSimulationActive) { this.trialSimulationActive = trialSimulationActive; }

    public String getSimulationType() { return simulationType; }
    public void setSimulationType(String simulationType) { this.simulationType = simulationType; }

    public LocalDateTime getSimulationActivatedAt() { return simulationActivatedAt; }
    public void setSimulationActivatedAt(LocalDateTime simulationActivatedAt) { this.simulationActivatedAt = simulationActivatedAt; }

    public LocalDateTime getSimulationExpiresAt() { return simulationExpiresAt; }
    public void setSimulationExpiresAt(LocalDateTime simulationExpiresAt) { this.simulationExpiresAt = simulationExpiresAt; }

    public String getSimulationActivatedBy() { return simulationActivatedBy; }
    public void setSimulationActivatedBy(String simulationActivatedBy) { this.simulationActivatedBy = simulationActivatedBy; }

    public String getSimulationReason() { return simulationReason; }
    public void setSimulationReason(String simulationReason) { this.simulationReason = simulationReason; }

    public boolean isRealTrialActive() { return realTrialActive; }
    public void setRealTrialActive(boolean realTrialActive) { this.realTrialActive = realTrialActive; }

    public boolean isEffectiveTrialActive() { return effectiveTrialActive; }
    public void setEffectiveTrialActive(boolean effectiveTrialActive) { this.effectiveTrialActive = effectiveTrialActive; }

    public boolean isEffectiveTrialExpired() { return effectiveTrialExpired; }
    public void setEffectiveTrialExpired(boolean effectiveTrialExpired) { this.effectiveTrialExpired = effectiveTrialExpired; }

    public long getRealTrialDaysRemaining() { return realTrialDaysRemaining; }
    public void setRealTrialDaysRemaining(long realTrialDaysRemaining) { this.realTrialDaysRemaining = realTrialDaysRemaining; }

    public long getEffectiveTrialDaysRemaining() { return effectiveTrialDaysRemaining; }
    public void setEffectiveTrialDaysRemaining(long effectiveTrialDaysRemaining) { this.effectiveTrialDaysRemaining = effectiveTrialDaysRemaining; }

    public LocalDateTime getRealTrialExpirationDate() { return realTrialExpirationDate; }
    public void setRealTrialExpirationDate(LocalDateTime realTrialExpirationDate) { this.realTrialExpirationDate = realTrialExpirationDate; }

    public List<FeatureEntitlementItem> getFeatures() { return features; }
    public void setFeatures(List<FeatureEntitlementItem> features) { this.features = features; }

    public void addFeature(FeatureEntitlementItem item) {
        this.features.add(item);
    }
}
