package com.example.life;

import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.Utils;
import jakarta.servlet.http.HttpSession;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import org.springframework.http.ResponseEntity;

@Controller
@RequestMapping("/api/checkout")
public class RazorpayController {

    @Value("${razorpay.api.key}")
    private String apiKey;

    @Value("${razorpay.api.secret}")
    private String apiSecret;

    @Autowired
    private UserRepository userRepository;

    // 1. Frontend calls this to generate an official Order ID before showing the popup
    @PostMapping("/create-order")
    @ResponseBody
    public ResponseEntity<String> createOrder(
            @RequestParam(value = "amount", required = false, defaultValue = "0") int amountInRupees,
            @RequestParam(value = "tier", required = false) String tier,
            HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return ResponseEntity.status(401).body("{\"error\": \"Unauthorized\"}");
        }

        int authoritativeAmount;
        try {
            authoritativeAmount = getAuthoritativeAmountInRupees(tier, amountInRupees);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body("{\"error\": \"" + e.getMessage() + "\"}");
        }

        try {
            RazorpayClient razorpay = new RazorpayClient(apiKey, apiSecret);
            
            JSONObject orderRequest = new JSONObject();
            orderRequest.put("amount", authoritativeAmount * 100); // Razorpay requires amounts in paise (1 INR = 100 paise)
            orderRequest.put("currency", "INR");
            orderRequest.put("receipt", "txn_" + System.currentTimeMillis() + "_" + user.getId());

            Order order = razorpay.orders.create(orderRequest);
            return ResponseEntity.ok(order.toString()); // Sends JSON back to browser
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.status(500).body("{\"error\": \"Payment gateway initialization failed.\"}");
        }
    }

    private int getAuthoritativeAmountInRupees(String tierName, int requestedAmount) {
        if (tierName != null && !tierName.isBlank()) {
            String clean = tierName.trim().toUpperCase();
            if ("COMMANDER".equals(clean)) {
                return (requestedAmount == 799) ? 799 : 999;
            } else if ("PRO_COMMANDER".equals(clean)) {
                return (requestedAmount == 2999) ? 2999 : 3999;
            }
        }
        // Strict allowlist validation of allowed pricing plans
        if (requestedAmount == 799 || requestedAmount == 999 || requestedAmount == 2999 || requestedAmount == 3999) {
            return requestedAmount;
        }
        throw new IllegalArgumentException("Invalid subscription tier or unauthorized price specified.");
    }

    // 2. Frontend submits the success tokens here to finalize the database upgrade
    @PostMapping("/verify")
    public String verifyPayment(
            @RequestParam("razorpay_payment_id") String paymentId,
            @RequestParam("razorpay_order_id") String orderId,
            @RequestParam("razorpay_signature") String signature,
            @RequestParam(value = "tier", required = false, defaultValue = "PRO_COMMANDER") String tier,
            HttpSession session) {
        
        try {
            User user = (User) session.getAttribute("loggedInUser");
            if (user == null) {
                return "redirect:/login";
            }

            // REPLAY ATTACK DEFENSE: Check if payment ID has already been recorded
            if (paymentId == null || paymentId.isBlank()) {
                return "redirect:/subscription?upgrade=failed&reason=invalid_payment_id";
            }
            User existingPaymentUser = userRepository.findByRazorpayPaymentId(paymentId.trim());
            if (existingPaymentUser != null) {
                return "redirect:/subscription?upgrade=failed&reason=payment_already_used";
            }

            // Verify that nobody tampered with the payment by checking the signature
            JSONObject options = new JSONObject();
            options.put("razorpay_order_id", orderId);
            options.put("razorpay_payment_id", paymentId);
            options.put("razorpay_signature", signature);

            boolean isSignatureValid = Utils.verifyPaymentSignature(options, apiSecret);

            if (isSignatureValid) {
                SubscriptionTier targetTier;
                try {
                    targetTier = SubscriptionTier.valueOf(tier != null ? tier.trim().toUpperCase() : "PRO_COMMANDER");
                    if (targetTier == SubscriptionTier.FREE || targetTier == SubscriptionTier.FREE_OPERATOR) {
                        targetTier = SubscriptionTier.COMMANDER;
                    }
                } catch (Exception ex) {
                    targetTier = SubscriptionTier.PRO_COMMANDER;
                }

                User dbUser = userRepository.findById(user.getId()).orElse(user);
                dbUser.setSubscriptionTier(targetTier);
                dbUser.setBillingActive(true);
                dbUser.setRazorpayPaymentId(paymentId.trim());
                
                userRepository.save(dbUser);
                session.setAttribute("loggedInUser", dbUser); // Refresh frontend session
                return "redirect:/dashboard?upgrade=success";
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return "redirect:/subscription?upgrade=failed";
    }
}