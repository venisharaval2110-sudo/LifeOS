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
    public String createOrder(@RequestParam("amount") int amountInRupees, HttpSession session) throws Exception {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "{\"error\": \"Unauthorized\"}";

        RazorpayClient razorpay = new RazorpayClient(apiKey, apiSecret);
        
        JSONObject orderRequest = new JSONObject();
        orderRequest.put("amount", amountInRupees * 100); // Razorpay requires amounts in paise (1 INR = 100 paise)
        orderRequest.put("currency", "INR");
        orderRequest.put("receipt", "txn_" + System.currentTimeMillis());

        Order order = razorpay.orders.create(orderRequest);
        return order.toString(); // Sends JSON back to browser
    }

    // 2. Frontend submits the success tokens here to finalize the database upgrade
    @PostMapping("/verify")
    public String verifyPayment(
            @RequestParam("razorpay_payment_id") String paymentId,
            @RequestParam("razorpay_order_id") String orderId,
            @RequestParam("razorpay_signature") String signature,
            @RequestParam("tier") String tier,
            HttpSession session) {
        
        try {
            // Verify that nobody tampered with the payment by checking the signature
            JSONObject options = new JSONObject();
            options.put("razorpay_order_id", orderId);
            options.put("razorpay_payment_id", paymentId);
            options.put("razorpay_signature", signature);

            boolean isSignatureValid = Utils.verifyPaymentSignature(options, apiSecret);

            if (isSignatureValid) {
                User user = (User) session.getAttribute("loggedInUser");
                if (user != null) {
                    // UPGRADE THE IDENTITY
                    SubscriptionTier targetTier;
                    try {
                        targetTier = SubscriptionTier.valueOf(tier != null ? tier.trim().toUpperCase() : "PRO_COMMANDER");
                    } catch (Exception ex) {
                        targetTier = SubscriptionTier.PRO_COMMANDER;
                    }
                    user.setSubscriptionTier(targetTier);
                    user.setBillingActive(true);
                    user.setRazorpayPaymentId(paymentId);
                    
                    userRepository.save(user);
                    session.setAttribute("loggedInUser", user); // Refresh frontend
                }
                return "redirect:/dashboard?upgrade=success";
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return "redirect:/pricing?upgrade=failed";
    }
}