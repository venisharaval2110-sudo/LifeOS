package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
public class AuthApiController {

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private PasswordResetRequestRepository resetRepo;

    @Autowired
    private SecurityLogRepository logRepo;

    @Autowired
    private RateLimitingService rateLimiter;

    /**
     * Endpoint for users on the login screen to request an admin-approved password reset.
     * Supports both application/json body and form urlencoded / query parameters.
     */
    @PostMapping("/api/auth/request-reset")
    public ResponseEntity<Map<String, Object>> requestReset(
            @RequestParam(value = "email", required = false) String emailParam,
            @RequestBody(required = false) Map<String, String> body,
            jakarta.servlet.http.HttpServletRequest httpRequest) {

        Map<String, Object> response = new HashMap<>();

        String clientIp = RateLimitingService.getClientIp(httpRequest);
        if (rateLimiter != null && !rateLimiter.tryAcquire("reset:" + clientIp, 10, 60)) {
            response.put("success", false);
            response.put("message", "Too many reset requests. Please wait a moment before trying again.");
            return ResponseEntity.status(429).body(response);
        }

        String rawEmail = (emailParam != null && !emailParam.trim().isEmpty())
                ? emailParam
                : (body != null ? body.get("email") : null);

        if (rawEmail == null || rawEmail.trim().isEmpty()) {
            response.put("success", false);
            response.put("message", "Operator email is required.");
            return ResponseEntity.badRequest().body(response);
        }

        String email = rawEmail.trim().toLowerCase();
        User user = userRepo.findByEmail(email);

        if (user == null) {
            // Anti-Enumeration: Return generic success response without exposing whether user exists
            response.put("success", true);
            response.put("message", "If an account with this email exists, a reset request has been queued.");
            return ResponseEntity.ok(response);
        }

        // Flag user as requesting reset
        user.setResetRequested(true);
        userRepo.save(user);

        // Record a new PENDING request in the dedicated table
        PasswordResetRequest request = new PasswordResetRequest(email, "PENDING");
        request.setRequestedAt(LocalDateTime.now());
        resetRepo.save(request);

        // Security log audit
        logRepo.save(new SecurityLog("Decryption key reset requested for operator " + email, "ALERT", user));

        response.put("success", true);
        response.put("message", "Reset request submitted successfully. Awaiting Overwatch Admin authorization.");
        return ResponseEntity.ok(response);
    }

    /**
     * Endpoint for users to check whether their reset request has been approved by the admin.
     * Returns:
     * - "APPROVED" -> "Request Approved. Your temporary decryption key is: 0000"
     * - "PENDING"  -> "Request Pending. Awaiting Overwatch Admin authorization."
     * - "NONE"     -> "No active reset request found for this operator."
     */
    @GetMapping("/api/auth/reset-status")
    public ResponseEntity<Map<String, Object>> checkResetStatus(
            @RequestParam(value = "email", required = false) String rawEmail,
            jakarta.servlet.http.HttpServletRequest httpRequest) {
        Map<String, Object> response = new HashMap<>();

        String clientIp = RateLimitingService.getClientIp(httpRequest);
        if (rateLimiter != null && !rateLimiter.tryAcquire("reset-status:" + clientIp, 30, 60)) {
            response.put("status", "BLOCKED");
            response.put("message", "Rate limit exceeded. Please wait a moment before trying again.");
            return ResponseEntity.status(429).body(response);
        }

        if (rawEmail == null || rawEmail.trim().isEmpty()) {
            response.put("status", "NONE");
            response.put("message", "Operator email is required.");
            return ResponseEntity.badRequest().body(response);
        }

        String email = rawEmail.trim().toLowerCase();
        User user = userRepo.findByEmail(email);
        if (user == null) {
            user = userRepo.findByEmail(rawEmail.trim());
        }
        Optional<PasswordResetRequest> latestReq = resetRepo.findTopByEmailOrderByRequestedAtDesc(email);
        if (latestReq.isEmpty() && !email.equals(rawEmail.trim())) {
            latestReq = resetRepo.findTopByEmailOrderByRequestedAtDesc(rawEmail.trim());
        }

        if (latestReq.isPresent()) {
            PasswordResetRequest req = latestReq.get();
            if ("APPROVED".equalsIgnoreCase(req.getStatus())) {
                String tempKey = req.getTemporaryKey();
                if (tempKey == null || tempKey.trim().isEmpty()) {
                    if (user != null && user.getVaultPassword() != null) {
                        tempKey = user.getVaultPassword();
                    } else {
                        tempKey = "0000";
                    }
                }
                response.put("status", "APPROVED");
                response.put("temporaryKey", tempKey);
                response.put("message", "Request Approved. Your temporary decryption key is: " + tempKey);

                // Single-view security: mark COMPLETED and wipe temporaryKey so it cannot be queried again
                req.setStatus("COMPLETED");
                req.setTemporaryKey(null);
                resetRepo.save(req);

                // Mark any other APPROVED requests for this operator as COMPLETED
                List<PasswordResetRequest> allReqs = resetRepo.findByEmailOrderByRequestedAtDesc(email);
                for (PasswordResetRequest r : allReqs) {
                    if ("APPROVED".equalsIgnoreCase(r.getStatus())) {
                        r.setStatus("COMPLETED");
                        r.setTemporaryKey(null);
                        resetRepo.save(r);
                    }
                }

                return ResponseEntity.ok(response);
            } else if ("PENDING".equalsIgnoreCase(req.getStatus())) {
                response.put("status", "PENDING");
                response.put("message", "Request Pending. Awaiting Overwatch Admin authorization.");
                return ResponseEntity.ok(response);
            } else if ("COMPLETED".equalsIgnoreCase(req.getStatus())) {
                response.put("status", "COMPLETED");
                response.put("message", "Temporary key has already been retrieved. Please authenticate with your credentials.");
                return ResponseEntity.ok(response);
            }
        }

        // Fallback check on user entity flag
        if (user != null && user.isResetRequested()) {
            response.put("status", "PENDING");
            response.put("message", "Request Pending. Awaiting Overwatch Admin authorization.");
            return ResponseEntity.ok(response);
        }

        response.put("status", "NONE");
        response.put("message", "No active reset request found for this operator.");
        return ResponseEntity.ok(response);
    }
}
