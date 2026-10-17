package com.example.life;

import org.springframework.stereotype.Service;

@Service
public class FeatureAccessService {

    /**
     * Check if user has at least COMMANDER tier access (or active 7-day all-access trial).
     * Required for Automated Bill Scanning.
     */
    public boolean hasCommanderAccess(User user) {
        if (user == null) {
            return false;
        }
        return user.hasPremiumAccess(SubscriptionTier.COMMANDER);
    }

    /**
     * Check if user has at least PRO_COMMANDER status (or active 7-day all-access trial).
     * Required for Pocket Lawyer AI and Advanced Audit Logs.
     */
    public boolean hasProAccess(User user) {
        if (user == null) {
            return false;
        }
        return user.hasPremiumAccess(SubscriptionTier.PRO_COMMANDER);
    }

    /**
     * Check if user has Enterprise status (or active 7-day all-access trial).
     */
    public boolean hasEnterpriseAccess(User user) {
        if (user == null) {
            return false;
        }
        return user.hasPremiumAccess(SubscriptionTier.ENTERPRISE_NEXUS);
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