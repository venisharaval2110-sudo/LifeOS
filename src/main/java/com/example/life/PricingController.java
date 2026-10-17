package com.example.life;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/pricing")
public class PricingController {

    @GetMapping("/current")
    public Map<String, Object> getCurrentPricing() {
        // In the future, this can pull from a Database or Stripe API. 
        // For now, we control the live pricing here.
        Map<String, Object> pricingData = new HashMap<>();
        pricingData.put("tier", "Enterprise Pro Tier");
        pricingData.put("price", 10000);
        pricingData.put("currency", "$");
        pricingData.put("billingCycle", "/yr");
        pricingData.put("description", "Full autonomous agent access. Unlimited telemetry data.");
        
        return pricingData;
    }
}