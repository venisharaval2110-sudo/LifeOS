package com.example.life;

public enum SubscriptionTier {
    FREE(0, "Free Operator"),
    FREE_OPERATOR(0, "Free Operator"),
    COMMANDER(1, "Commander"),
    PRO_COMMANDER(2, "Pro Commander"),
    ENTERPRISE_NEXUS(2, "Enterprise Nexus");

    private final int rank;
    private final String displayName;

    SubscriptionTier(int rank, String displayName) {
        this.rank = rank;
        this.displayName = displayName;
    }

    public int getRank() {
        return rank;
    }

    public String getDisplayName() {
        return displayName;
    }

    public boolean meetsRequirement(SubscriptionTier requiredTier) {
        if (requiredTier == null) return true;
        return this.rank >= requiredTier.rank;
    }
}