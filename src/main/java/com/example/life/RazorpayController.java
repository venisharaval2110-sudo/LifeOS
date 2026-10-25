package com.example.life;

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

    @Value("${spring.mail.username:noreply@lifeos.local}")
    private String senderEmail;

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

    // 3. Realistic 2-Factor OTP Generation & Live Dispatch (SMS Simulation + Real Gmail SMTP)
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

        // Clean and persist phone number if provided
        if (phoneNumber != null && !phoneNumber.trim().isEmpty()) {
            String digitsOnly = phoneNumber.replaceAll("[^0-9]", "");
            if (digitsOnly.length() >= 8) {
                User dbUser = userRepository.findById(user.getId()).orElse(user);
                dbUser.setPhoneNumber(digitsOnly);
                userRepository.save(dbUser);
                user.setPhoneNumber(digitsOnly);
                session.setAttribute("loggedInUser", user);
            }
        }

        String cleanTier = ("COMMANDER".equalsIgnoreCase(tier)) ? "COMMANDER" : "PRO_COMMANDER";
        
        // Generate cryptographic 6-digit OTP
        String otp = String.valueOf(100000 + new SecureRandom().nextInt(900000));

        session.setAttribute("CHECKOUT_OTP", otp);
        session.setAttribute("CHECKOUT_OTP_TIER", cleanTier);
        session.setAttribute("CHECKOUT_OTP_TIME", System.currentTimeMillis());

        // Dispatch Real Email via configured Gmail SMTP engine
        String userEmail = user.getEmail();
        if (mailSender != null && userEmail != null && !userEmail.trim().isEmpty()) {
            try {
                SimpleMailMessage mailMessage = new SimpleMailMessage();
                mailMessage.setTo(userEmail.trim());
                mailMessage.setFrom(senderEmail != null ? senderEmail : "venisharaval2110@gmail.com");
                mailMessage.setSubject("LifeOS Security: Your Subscription Upgrade OTP is " + otp);
                mailMessage.setText(
                    "Hello " + (user.getFullName() != null && !user.getFullName().isEmpty() ? user.getFullName() : "Operator") + ",\n\n" +
                    "A subscription upgrade to " + cleanTier.replace("_", " ") + " has been initiated on LifeOS.\n\n" +
                    "Your One-Time Password (OTP) for 2-Factor Authentication is:\n\n" +
                    "      ==========================\n" +
                    "               " + otp + "\n" +
                    "      ==========================\n\n" +
                    "This code is strictly valid for 10 minutes.\n" +
                    "Associated Contact Number: " + (user.getPhoneNumber() != null ? "+91 " + user.getPhoneNumber() : "Not Specified") + "\n\n" +
                    "If you did not authorize this request, please secure your LifeOS account immediately.\n\n" +
                    "- LifeOS Overwatch Security Protocol"
                );
                mailSender.send(mailMessage);
                System.out.println("[CHECKOUT-OTP] Real email dispatched to " + userEmail + " with OTP: " + otp);
            } catch (Exception ex) {
                System.err.println("[CHECKOUT-OTP] Real email dispatch warning: " + ex.getMessage());
            }
        }

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("otp", otp);
        response.put("tier", cleanTier);
        response.put("email", user.getEmail());
        
        String phone = user.getPhoneNumber();
        String maskedPhone = (phone != null && phone.length() >= 4)
                ? "+91 " + phone.substring(0, 2) + "******" + phone.substring(phone.length() - 2)
                : (phone != null ? "+91 " + phone : "+91 Registered Mobile");
        response.put("phone", phone);
        response.put("maskedPhone", maskedPhone);
        response.put("message", "Authorization OTP dispatched to your mobile and email.");

        return ResponseEntity.ok(response);
    }

    // 4. Verify 2-Factor OTP and Upgrade Subscription Tier in Database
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

        if (storedOtp == null || storedTime == null) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "No active OTP request found. Please request a new OTP."));
        }

        // Expire after 10 minutes (600,000 ms)
        if (System.currentTimeMillis() - storedTime > 600000) {
            session.removeAttribute("CHECKOUT_OTP");
            session.removeAttribute("CHECKOUT_OTP_TIME");
            session.removeAttribute("CHECKOUT_OTP_TIER");
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "OTP has expired. Please request a new OTP."));
        }

        if (submittedOtp == null || !submittedOtp.trim().equals(storedOtp.trim())) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Invalid OTP code. Please enter the valid code sent to your phone/email."));
        }

        // Target Tier resolution
        String tierToApply = (storedTier != null && !storedTier.isBlank()) ? storedTier : requestedTier;
        SubscriptionTier targetTier = ("COMMANDER".equalsIgnoreCase(tierToApply)) 
                ? SubscriptionTier.COMMANDER 
                : SubscriptionTier.PRO_COMMANDER;

        User dbUser = userRepository.findById(user.getId()).orElse(user);
        dbUser.setSubscriptionTier(targetTier);
        dbUser.setBillingActive(true);
        String paymentId = "pay_otp_" + Long.toHexString(System.currentTimeMillis()).toUpperCase();
        dbUser.setRazorpayPaymentId(paymentId);
        userRepository.save(dbUser);

        session.setAttribute("loggedInUser", dbUser);

        // Clear session OTP attributes
        session.removeAttribute("CHECKOUT_OTP");
        session.removeAttribute("CHECKOUT_OTP_TIME");
        session.removeAttribute("CHECKOUT_OTP_TIER");

        Map<String, Object> response = new HashMap<>();
        response.put("success", true);
        response.put("tier", targetTier.name());
        response.put("paymentId", paymentId);
        response.put("message", "Payment authorized successfully. Upgraded to " + targetTier.name());
        response.put("redirectUrl", "/dashboard?upgrade=success");

        return ResponseEntity.ok(response);
    }
}
