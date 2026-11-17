package com.example.life;

import org.springframework.stereotype.Service;

@Service
public class FeatureAccessService {

    /**
     * Check if user has at least COMMANDER tier access.
     * Required for Automated Bill Scanning.
     */
    public boolean hasCommanderAccess(User user) {
        if (user == null) {
            return false;
        }
        return user.isPaidCommander();
    }

    /**
     * Check if user has at least PRO_COMMANDER status.
     * Required for Pocket Lawyer AI and Advanced Audit Logs.
     */
    public boolean hasProAccess(User user) {
        if (user == null) {
            return false;
        }
        return user.hasProAccess();
    }

    /**
     * Check if user has Enterprise status.
     */
    public boolean hasEnterpriseAccess(User user) {
        if (user == null) {
            return false;
        }
        return user.getSubscriptionTier() != null && user.getSubscriptionTier().meetsRequirement(SubscriptionTier.ENTERPRISE_NEXUS);
    }

    /**
     * Generic requirement check.
     */
    public boolean hasAccess(User user, SubscriptionTier requiredTier) {
        if (user == null) {
            return false;
        }
        return user.hasPremiumAccess(requiredTier);
    }
}