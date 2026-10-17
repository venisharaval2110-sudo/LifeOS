package com.example.life;

import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class FinancialService {

    public double selectTotalAssetValue(List<PhysicalAsset> assets) {
        if (assets == null) return 0.0;
        return assets.stream()
            .filter(a -> a.getStatus() == null || !a.getStatus().equalsIgnoreCase("deleted"))
            .mapToDouble(a -> {
                if (a.getCurrentValuation() != null && a.getCurrentValuation() >= 0) {
                    return a.getCurrentValuation();
                }
                if (a.getPurchasePrice() != null && a.getPurchasePrice() >= 0) {
                    return a.getPurchasePrice();
                }
                return 0.0;
            }).sum();
    }

    public double selectTotalLiabilities(List<PhysicalAsset> assets) {
        return 0.0;
    }

    public double selectTotalNetWorth(List<PhysicalAsset> assets) {
        return selectTotalAssetValue(assets) - selectTotalLiabilities(assets);
    }

    public double selectMonthlySubscriptionBurn(List<Subscription> subscriptions) {
        if (subscriptions == null) return 0.0;
        return subscriptions.stream()
            .filter(s -> s.getStatus() == null || s.getStatus().equalsIgnoreCase("active"))
            .filter(s -> s.getCost() != null && s.getCost() >= 0)
            .mapToDouble(s -> {
                double cost = s.getCost();
                String cycle = s.getCycle();
                if (cycle == null) return cost;
                switch (cycle.toUpperCase()) {
                    case "YEARLY": return cost / 12.0;
                    case "BIANNUALLY": return cost / 6.0;
                    case "QUARTERLY": return cost / 3.0;
                    case "MONTHLY":
                    default: return cost;
                }
            }).sum();
    }

    public double selectMonthlyRecurringBillBurn() {
        return 0.0;
    }

    public double selectMonthlyBurn(List<Subscription> subscriptions) {
        return selectMonthlySubscriptionBurn(subscriptions) + selectMonthlyRecurringBillBurn();
    }

    public long selectActiveSubscriptionCount(List<Subscription> subscriptions) {
        if (subscriptions == null) return 0;
        return subscriptions.stream()
            .filter(s -> s.getStatus() == null || s.getStatus().equalsIgnoreCase("active"))
            .count();
    }
}
