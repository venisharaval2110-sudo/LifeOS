package com.example.life;

import com.example.life.sms.SmsDeliveryResult;
import com.example.life.sms.SmsService;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.Utils;
import jakarta.servlet.http.HttpSession;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.HashMap;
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

    @Autowired(required = false)
    private JavaMailSender mailSender;

    @Autowired(required = false)
    private SmsService smsService;

    @Value("${spring.mail.username:noreply@lifeos.local}")
    private String senderEmail;

    @Value("${lifeos.checkout.demo-mode:false}")
    private boolean checkoutDemoMode;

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

    // 3. Secure 2-Factor OTP Generation & Live Dispatch (SMS Gateway + Real Gmail SMTP)
    @PostMapping("/send-otp")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> sendOtp(
            @RequestParam(value = "tier", required = false, defaultValue = "PRO_COMMANDER") String tier,
            @RequestParam(value = "phoneNumber", required = false) String phoneNumber,
            HttpSession session) {
        
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "Unauthorized. Please log in."));
        }

        // 60-Second Resend Cooldown Rate-Limiting
        Long lastSent = (Long) session.getAttribute("CHECKOUT_OTP_LAST_SENT");
        if (lastSent != null && (System.currentTimeMillis() - lastSent) < 60000) {
            long remaining = 60 - ((System.currentTimeMillis() - lastSent) / 1000);
            Map<String, Object> err = new HashMap<>();
            err.put("success", false);
            err.put("message", "Please wait " + remaining + " seconds before requesting a new code.");
            err.put("cooldownRemaining", remaining);
            return ResponseEntity.status(429).body(err);
        }

        // Clean and persist phone number if provided
        String phone = user.getPhoneNumber();
        if (phoneNumber != null && !phoneNumber.trim().isEmpty()) {
            String digitsOnly = phoneNumber.replaceAll("[^0-9]", "");
            if (digitsOnly.length() >= 8) {
                User dbUser = userRepository.findById(user.getId()).orElse(user);
                dbUser.setPhoneNumber(digitsOnly);
                userRepository.save(dbUser);
                user.setPhoneNumber(digitsOnly);
                session.setAttribute("loggedInUser", user);
                phone = digitsOnly;
            }
        }

        if (phone == null || phone.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "A verified mobile number is required for 2FA."));
        }

        String cleanTier = ("COMMANDER".equalsIgnoreCase(tier)) ? "COMMANDER" : "PRO_COMMANDER";
        
        // Generate cryptographic 6-digit OTP
        String otp = String.valueOf(100000 + new SecureRandom().nextInt(900000));

        // Enforce 5-minute expiry & reset failed attempts counter
        long currentTime = System.currentTimeMillis();
        session.setAttribute("CHECKOUT_OTP", otp);
        session.setAttribute("CHECKOUT_OTP_TIER", cleanTier);
        session.setAttribute("CHECKOUT_OTP_TIME", currentTime);
        session.setAttribute("CHECKOUT_OTP_LAST_SENT", currentTime);
        session.setAttribute("CHECKOUT_OTP_ATTEMPTS", 0);
        session.setAttribute("CHECKOUT_IDENTITY_VERIFIED", false);

        String maskedPhone = maskPhoneNumber(phone);
        String maskedEmail = maskEmailAddress(user.getEmail());

        // Dispatch Real Email via configured Gmail SMTP engine
        String userEmail = user.getEmail();
        if (mailSender != null && userEmail != null && !userEmail.trim().isEmpty()) {
            try {
                SimpleMailMessage mailMessage = new SimpleMailMessage();
                mailMessage.setTo(userEmail.trim());
                mailMessage.setFrom(senderEmail != null ? senderEmail : "venisharaval2110@gmail.com");
                mailMessage.setSubject("LifeOS Security: Your Verification Code");
                mailMessage.setText(
                    "Hello " + (user.getFullName() != null && !user.getFullName().isEmpty() ? user.getFullName() : "Operator") + ",\n\n" +
                    "A subscription upgrade request to " + cleanTier.replace("_", " ") + " has been initiated on LifeOS.\n\n" +
                    "Your One-Time Password (OTP) for identity verification is:\n\n" +
                    "      ==========================\n" +
                    "               " + otp + "\n" +
                    "      ==========================\n\n" +
                    "This code is strictly valid for 5 minutes.\n" +
                    "Destination: " + maskedPhone + "\n\n" +
                    "If you did not authorize this request, please secure your LifeOS account immediately.\n\n" +
                    "- LifeOS Overwatch Security Protocol"
                );
                mailSender.send(mailMessage);
                System.out.println("[CHECKOUT-OTP] Real email dispatched to " + userEmail);
            } catch (Exception ex) {
                System.err.println("[CHECKOUT-OTP] Real email dispatch warning: " + ex.getMessage());
            }
        }

        // Dispatch Genuine SMS via configured SMS Service Gateway
        if (smsService != null) {
            try {
                String smsMessage = "LifeOS Security Code: " + otp + ". Valid for 5 minutes. Do not share this code.";
                SmsDeliveryResult smsResult = smsService.sendSms(phone, smsMessage);
                System.out.println("[CHECKOUT-OTP] SMS dispatch status: " + smsResult.isDelivered() + " (provider: " + smsResult.getProvider() + ")");
            } catch (Exception ex) {
                System.err.println("[CHECKOUT-OTP] SMS dispatch error: " + ex.getMessage());
            }
        }

        // Return clean security response without OTP disclosure
        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("tier", cleanTier);
        response.put("maskedEmail", maskedEmail);
        response.put("maskedPhone", maskedPhone);
        response.put("cooldownSeconds", 60);
        response.put("expirySeconds", 300);
        response.put("demoMode", checkoutDemoMode);
        response.put("message", "Verification code sent to your verified contact details.");

        return ResponseEntity.ok(response);
    }

    // 4. Verify 2-Factor OTP Challenge
    @PostMapping("/verify-otp")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> verifyOtp(
            @RequestParam("otp") String submittedOtp,
            @RequestParam(value = "tier", required = false) String requestedTier,
            HttpSession session) {
        
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "Unauthorized. Please log in."));
        }

        String storedOtp = (String) session.getAttribute("CHECKOUT_OTP");
        Long storedTime = (Long) session.getAttribute("CHECKOUT_OTP_TIME");
        String storedTier = (String) session.getAttribute("CHECKOUT_OTP_TIER");
        Integer attempts = (Integer) session.getAttribute("CHECKOUT_OTP_ATTEMPTS");

        if (storedOtp == null || storedTime == null) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "No active verification challenge found. Please request a new code."));
        }

        // Strict 5-Minute Expiry (300,000 ms)
        if (System.currentTimeMillis() - storedTime > 300000) {
            session.removeAttribute("CHECKOUT_OTP");
            session.removeAttribute("CHECKOUT_OTP_TIME");
            session.removeAttribute("CHECKOUT_OTP_TIER");
            session.removeAttribute("CHECKOUT_OTP_ATTEMPTS");
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Verification code has expired. Please request a new code."));
        }

        // Enforce Maximum 5 Failed Attempts Lockout
        if (attempts == null) attempts = 0;
        attempts++;
        session.setAttribute("CHECKOUT_OTP_ATTEMPTS", attempts);

        if (submittedOtp == null || !submittedOtp.trim().equals(storedOtp.trim())) {
            int remaining = Math.max(0, 5 - attempts);
            if (remaining == 0) {
                // Invalidate challenge upon exceeding max attempts
                session.removeAttribute("CHECKOUT_OTP");
                session.removeAttribute("CHECKOUT_OTP_TIME");
                session.removeAttribute("CHECKOUT_OTP_TIER");
                session.removeAttribute("CHECKOUT_OTP_ATTEMPTS");
                return ResponseEntity.status(429).body(Map.of("success", false, "message", "Maximum verification attempts exceeded. Challenge invalidated. Please request a new code."));
            }
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Invalid verification code. " + remaining + " attempts remaining."));
        }

        // Single-Use Consumption: challenge immediately invalidated upon verification
        session.removeAttribute("CHECKOUT_OTP");
        session.removeAttribute("CHECKOUT_OTP_TIME");
        session.removeAttribute("CHECKOUT_OTP_ATTEMPTS");
        session.setAttribute("CHECKOUT_IDENTITY_VERIFIED", true);
        session.setAttribute("CHECKOUT_VERIFIED_TIER", storedTier);

        // Target Tier resolution
        String tierToApply = (storedTier != null && !storedTier.isBlank()) ? storedTier : requestedTier;
        SubscriptionTier targetTier = ("COMMANDER".equalsIgnoreCase(tierToApply)) 
                ? SubscriptionTier.COMMANDER 
                : SubscriptionTier.PRO_COMMANDER;

        if (checkoutDemoMode) {
            // Demo mode: Explicitly activate demo subscription in DB
            User dbUser = userRepository.findById(user.getId()).orElse(user);
            dbUser.setSubscriptionTier(targetTier);
            dbUser.setBillingActive(true);
            String paymentId = "demo_" + Long.toHexString(System.currentTimeMillis()).toUpperCase();
            dbUser.setRazorpayPaymentId(paymentId);
            userRepository.save(dbUser);
            session.setAttribute("loggedInUser", dbUser);

            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("mode", "DEMO");
            response.put("tier", targetTier.name());
            response.put("paymentId", paymentId);
            response.put("message", "Demo subscription activated — no real payment processed.");
            response.put("redirectUrl", "/dashboard?upgrade=demo_success");
            return ResponseEntity.ok(response);
        } else {
            // Standard Production Mode: Identity verification succeeded; advance to Razorpay checkout
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("mode", "PAYMENT");
            response.put("tier", targetTier.name());
            response.put("message", "Identity verified successfully. Proceeding to secure payment.");
            return ResponseEntity.ok(response);
        }
    }

    private String maskPhoneNumber(String phone) {
        if (phone == null || phone.isBlank()) {
            return "+91 ******0000";
        }
        String digits = phone.replaceAll("[^0-9]", "");
        if (digits.length() < 4) {
            return "+91 ******" + digits;
        }
        String last4 = digits.substring(digits.length() - 4);
        return "+91 ******" + last4;
    }

    private String maskEmailAddress(String email) {
        if (email == null || email.isBlank() || !email.contains("@")) {
            return "u***@example.com";
        }
        String[] parts = email.split("@", 2);
        String name = parts[0];
        String domain = parts[1];
        if (name.length() <= 1) {
            return name + "***@" + domain;
        }
        return name.charAt(0) + "***@" + domain;
    }
}
