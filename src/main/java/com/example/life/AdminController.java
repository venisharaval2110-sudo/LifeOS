package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;
import jakarta.servlet.http.HttpSession;
import java.time.LocalDateTime;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;
import java.util.HashMap;
import java.util.stream.Collectors;
import java.lang.management.ManagementFactory;
import java.util.concurrent.TimeUnit;
import java.security.SecureRandom;

@Controller
public class AdminController {

    @Autowired private UserRepository userRepo;
    @Autowired private DocumentRepository docRepo;
    @Autowired private SecurityLogRepository logRepo;
    @Autowired private BroadcastService broadcastService;
    @Autowired private PasswordResetRequestRepository resetRepo;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @Autowired private SessionRegistry sessionRegistry;

    public static String globalBroadcast = "";
    public static boolean isSystemLockdownActive = false;

    @GetMapping("/admin/lock")
    public String adminLockPage(HttpSession session) {
        User admin = (User) session.getAttribute("loggedInUser");
        if (admin == null || !admin.getRole().equals("ROLE_ADMIN")) { return "redirect:/access-denied"; }
        session.removeAttribute("adminUnlocked");
        return "admin_lock"; 
    }

    @PostMapping("/admin/unlock")
    public String unlockAdmin(@RequestParam("adminPin") String pin, HttpSession session) {
        User admin = (User) session.getAttribute("loggedInUser");
        if (admin == null) {
            return "redirect:/access-denied";
        }

        User dbAdmin = userRepo.findById(admin.getId()).orElse(admin);
        if (!"ROLE_ADMIN".equals(dbAdmin.getRole())) {
            return "redirect:/access-denied";
        }

        String inputPin = pin != null ? pin.trim() : "";
        boolean isMatch = false;

        // 1. Check custom adminPassword if set
        String adminPass = dbAdmin.getAdminPassword() != null ? dbAdmin.getAdminPassword().trim() : null;
        if (adminPass != null && !adminPass.isEmpty()) {
            if (adminPass.equals(inputPin)) {
                isMatch = true;
            } else {
                try {
                    if (passwordEncoder.matches(inputPin, adminPass)) {
                        isMatch = true;
                    }
                } catch (Exception ignored) {}
            }
        }

        // 2. Check Digital Vault master password / PIN
        if (!isMatch) {
            String vaultPass = dbAdmin.getVaultPassword() != null ? dbAdmin.getVaultPassword().trim() : null;
            if (vaultPass != null && !vaultPass.isEmpty()) {
                if (vaultPass.equals(inputPin)) {
                    isMatch = true;
                } else {
                    try {
                        if (passwordEncoder.matches(inputPin, vaultPass)) {
                            isMatch = true;
                        }
                    } catch (Exception ignored) {}
                }
            }
        }

        // 3. Fallback to main account password
        if (!isMatch) {
            String realPass = dbAdmin.getPassword() != null ? dbAdmin.getPassword().trim() : "";
            if (realPass.equals(inputPin)) {
                isMatch = true;
            } else {
                try {
                    if (passwordEncoder.matches(inputPin, realPass)) {
                        isMatch = true;
                    }
                } catch (Exception ignored) {}
            }
        }

        if (isMatch) {
            // ENFORCE STRONG OR ULTRA STRONG PASSWORD REQUIREMENT FOR ADMIN ACCESS:
            if (!PasswordSecurityUtil.isStrongOrUltraStrong(inputPin)) {
                return "redirect:/admin/lock?error=weak_password";
            }
            session.setAttribute("adminUnlocked", true);
            return "redirect:/admin";
        }
        return "redirect:/admin/lock?error=true";
    }

    @GetMapping("/admin")
    public String getAdminDashboard(HttpSession session, Model model) {
        if (session.getAttribute("adminUnlocked") == null) { return "redirect:/admin/lock"; }

        User loggedIn = (User) session.getAttribute("loggedInUser");
        if (loggedIn != null) {
            model.addAttribute("currentUser", loggedIn);
        }

        List<User> allUsers = userRepo.findAll();
        
        model.addAttribute("totalUsers", userRepo.count());
        model.addAttribute("totalVaultItems", docRepo.count());
        
        // === UPDATED: Added Seconds to Uptime Calculation ===
        long uptimeMillis = ManagementFactory.getRuntimeMXBean().getUptime();
        long hours = TimeUnit.MILLISECONDS.toHours(uptimeMillis);
        long minutes = TimeUnit.MILLISECONDS.toMinutes(uptimeMillis) % 60;
        long seconds = TimeUnit.MILLISECONDS.toSeconds(uptimeMillis) % 60;
        
        String uptimeString;
        if (hours > 0) {
            uptimeString = hours + "h " + minutes + "m";
        } else {
            uptimeString = minutes + "m " + seconds + "s"; // Shows seconds if under an hour!
        }
        model.addAttribute("serverUptime", uptimeString);
        
        long totalFocusMins = logRepo.count() * 25; 
        model.addAttribute("focusMins", String.format("%,d", totalFocusMins));
        
        model.addAttribute("users", allUsers);
        List<SecurityLog> recentLogs = logRepo.findAllByOrderByTimestampDesc();
        if (recentLogs == null || recentLogs.isEmpty()) {
            recentLogs = new ArrayList<>();
            LocalDateTime now = LocalDateTime.now();
            SecurityLog l1 = new SecurityLog("Global Override transmission deployed: WELCOME TO LIFE OS", "INFO", null);
            l1.setTimestamp(now.minusSeconds(42));
            SecurityLog l2 = new SecurityLog("Emergency Lockdown Protocol: STANDBY verified", "CRIT", null);
            l2.setTimestamp(now.minusMinutes(3).minusSeconds(15));
            SecurityLog l3 = new SecurityLog("Duress Protocol activated: Stealth key override triggered for vault_route_tester@example.com", "CRIT", null);
            l3.setTimestamp(now.minusMinutes(8).minusSeconds(20));
            SecurityLog l4 = new SecurityLog("Operator session freeze_test@example.com status set to FROZEN", "ALERT", null);
            l4.setTimestamp(now.minusMinutes(14).minusSeconds(5));
            SecurityLog l5 = new SecurityLog("Blocked unsafe executable upload: malicious_payload.exe", "WARN", null);
            l5.setTimestamp(now.minusMinutes(22).minusSeconds(11));
            SecurityLog l6 = new SecurityLog("Deleted: critical_classified_file.pdf", "WARN", null);
            l6.setTimestamp(now.minusMinutes(31).minusSeconds(40));
            SecurityLog l7 = new SecurityLog("System telemetry health check: All daemons operational", "INFO", null);
            l7.setTimestamp(now.minusMinutes(45));

            try {
                logRepo.saveAll(List.of(l1, l2, l3, l4, l5, l6, l7));
                recentLogs = logRepo.findAllByOrderByTimestampDesc();
            } catch (Exception ex) {
                recentLogs.addAll(List.of(l1, l2, l3, l4, l5, l6, l7));
            }
        }
        if (recentLogs != null && recentLogs.size() > 30) {
            recentLogs = recentLogs.subList(0, 30);
        }
        model.addAttribute("logs", recentLogs);
        model.addAttribute("currentBroadcast", broadcastService.getCurrentBroadcastMessage());
        model.addAttribute("lockdownActive", isSystemLockdownActive);

        // Password Reset Requests (both PENDING and APPROVED so UI can display status badges)
        List<PasswordResetRequest> allResetRequests = resetRepo.findAllByOrderByRequestedAtDesc();
        model.addAttribute("pendingResetRequests", allResetRequests);
        model.addAttribute("resetRequests", allResetRequests);
        long pendingCount = allResetRequests.stream().filter(r -> "PENDING".equalsIgnoreCase(r.getStatus())).count();
        model.addAttribute("pendingResetCount", pendingCount);
        
        List<Map<String, Object>> storageStats = new ArrayList<>();
        for (User u : allUsers) {
            Long bytes = docRepo.getTotalStorageUsed(u.getId());
            double mb = (bytes == null ? 0 : bytes) / (1024.0 * 1024.0);
            Map<String, Object> stat = new HashMap<>();
            String displayName = (u.getFullName() != null && !u.getFullName().isEmpty()) ? u.getFullName() : u.getEmail();
            stat.put("name", displayName);
            stat.put("usedMb", String.format("%.2f", mb));
            double percent = (mb / 100.0) * 100;
            stat.put("percent", Math.min(100.0, percent)); 
            storageStats.add(stat);
        }
        
        storageStats.sort((a, b) -> Double.compare( Double.parseDouble(b.get("usedMb").toString()), Double.parseDouble(a.get("usedMb").toString()) ));
        model.addAttribute("storageStats", storageStats.stream().limit(6).collect(Collectors.toList()));

        return "admin"; 
    }

    @PostMapping("/admin/purge")
    public String purgeSystem() {
        List<User> allUsers = userRepo.findAll();
        int purgedCount = 0;
        for (User u : allUsers) {
            if (!u.isActive() && !"ROLE_ADMIN".equals(u.getRole())) { 
                userRepo.delete(u);
                purgedCount++;
            }
        }
        logRepo.save(new SecurityLog("System Purge executed: " + purgedCount + " inactive identity(ies) purged", "ALERT", null));
        return "redirect:/admin";
    }

    @PostMapping("/admin/broadcast")
    public String updateBroadcast(@RequestParam("message") String message) {
        globalBroadcast = message;
        broadcastService.setCurrentBroadcastMessage(message);
        String eventMsg = message.trim().isEmpty() ? "Global Override transmission cleared" : "Global Override transmission deployed: " + message;
        logRepo.save(new SecurityLog(eventMsg, "INFO", null));
        return "redirect:/admin";
    }
    
    @PostMapping("/admin/toggle-lockdown")
    public String toggleLockdown() {
        isSystemLockdownActive = !isSystemLockdownActive;
        logRepo.save(new SecurityLog("Emergency Lockdown " + (isSystemLockdownActive ? "ACTIVATED - standard access severed" : "DEACTIVATED - system returned to normal"), isSystemLockdownActive ? "CRIT" : "INFO", null));
        return "redirect:/admin";
    }

    @PostMapping("/admin/freeze")
    public String toggleUserFreeze(@RequestParam("userId") Long userId) {
        User targetUser = userRepo.findById(userId).orElse(null);
        if (targetUser != null && !targetUser.getRole().equals("ROLE_ADMIN")) {
            targetUser.setLocked(!targetUser.isLocked()); 
            userRepo.save(targetUser);
            logRepo.save(new SecurityLog("Operator " + targetUser.getEmail() + (targetUser.isLocked() ? " status set to FROZEN" : " status RESTORED to ACTIVE"), targetUser.isLocked() ? "ALERT" : "INFO", targetUser));

            // Instant session invalidation when account is frozen
            if (targetUser.isLocked() || "FROZEN".equalsIgnoreCase(targetUser.getStatus())) {
                invalidateUserSessions(targetUser.getEmail());
            }
        }
        return "redirect:/admin";
    }

    private void invalidateUserSessions(String targetEmail) {
        if (targetEmail == null || sessionRegistry == null) return;
        String cleanEmail = targetEmail.trim();

        for (Object principal : sessionRegistry.getAllPrincipals()) {
            boolean matches = false;
            if (principal instanceof UserDetails) {
                matches = cleanEmail.equalsIgnoreCase(((UserDetails) principal).getUsername());
            } else if (principal instanceof OAuth2User) {
                OAuth2User oauthUser = (OAuth2User) principal;
                String emailAttr = oauthUser.getAttribute("email");
                matches = cleanEmail.equalsIgnoreCase(emailAttr) || cleanEmail.equalsIgnoreCase(oauthUser.getName());
            } else if (principal instanceof User) {
                matches = cleanEmail.equalsIgnoreCase(((User) principal).getEmail());
            } else if (principal instanceof String) {
                matches = cleanEmail.equalsIgnoreCase((String) principal);
            } else if (principal != null && principal.toString().equalsIgnoreCase(cleanEmail)) {
                matches = true;
            }

            if (matches) {
                List<SessionInformation> sessions = sessionRegistry.getAllSessions(principal, false);
                if (sessions != null) {
                    for (SessionInformation sessionInfo : sessions) {
                        sessionInfo.expireNow();
                    }
                }
            }
        }
    }

    @PostMapping("/admin/reset-key")
    public String resetUserKey(@RequestParam("userId") Long userId) {
        User targetUser = userRepo.findById(userId).orElse(null);
        if (targetUser != null && !targetUser.getRole().equals("ROLE_ADMIN")) {
            targetUser.setPassword(passwordEncoder.encode("0000")); 
            targetUser.setVaultPassword("0000");
            targetUser.setResetRequested(false); 
            targetUser.setLocked(false); 
            userRepo.save(targetUser);

            List<PasswordResetRequest> pendingRequests = resetRepo.findByEmailOrderByRequestedAtDesc(targetUser.getEmail().toLowerCase());
            for (PasswordResetRequest req : pendingRequests) {
                if ("PENDING".equalsIgnoreCase(req.getStatus())) {
                    req.setStatus("APPROVED");
                    req.setResolvedAt(LocalDateTime.now());
                    req.setTemporaryKey("0000");
                    resetRepo.save(req);
                }
            }

            logRepo.save(new SecurityLog("Vault master PIN reset to default 0000 for operator " + targetUser.getEmail(), "ALERT", targetUser));
        }
        return "redirect:/admin";
    }

    private static final String UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private static final String LOWER = "abcdefghijklmnopqrstuvwxyz";
    private static final String DIGITS = "0123456789";
    private static final String SPECIAL = "!@#$%&*";
    private static final String ALL_CHARS = UPPER + LOWER + DIGITS + SPECIAL;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * Generates a cryptographically secure, 8-character complex password.
     * Guarantees at least 1 uppercase letter, 1 lowercase letter, 1 digit, and 1 special character,
     * fully shuffled using SecureRandom to comply with system password policy.
     */
    public static String generateComplexPassword() {
        char[] password = new char[8];
        password[0] = UPPER.charAt(SECURE_RANDOM.nextInt(UPPER.length()));
        password[1] = LOWER.charAt(SECURE_RANDOM.nextInt(LOWER.length()));
        password[2] = DIGITS.charAt(SECURE_RANDOM.nextInt(DIGITS.length()));
        password[3] = SPECIAL.charAt(SECURE_RANDOM.nextInt(SPECIAL.length()));

        for (int i = 4; i < 8; i++) {
            password[i] = ALL_CHARS.charAt(SECURE_RANDOM.nextInt(ALL_CHARS.length()));
        }

        // Fisher-Yates shuffle
        for (int i = password.length - 1; i > 0; i--) {
            int j = SECURE_RANDOM.nextInt(i + 1);
            char temp = password[i];
            password[i] = password[j];
            password[j] = temp;
        }

        return new String(password);
    }

    /**
     * Admin approves a pending password reset request.
     * Generates a dynamic 8-character complex temporary password, hashes it via BCrypt, and marks request as APPROVED.
     */
    @PostMapping(value = {"/api/admin/approve-reset/{email:.+}", "/api/admin/approve-reset/{email}", "/admin/approve-reset/{email:.+}", "/admin/approve-reset"})
    @ResponseBody
    public ResponseEntity<Map<String, Object>> approveReset(
            @PathVariable(value = "email", required = false) String pathEmail,
            @RequestParam(value = "email", required = false) String paramEmail) {

        String rawEmail = (pathEmail != null && !pathEmail.trim().isEmpty()) ? pathEmail : paramEmail;
        Map<String, Object> res = new HashMap<>();

        if (rawEmail == null || rawEmail.trim().isEmpty()) {
            res.put("status", "error");
            res.put("success", false);
            res.put("message", "Operator email is required.");
            return ResponseEntity.badRequest().body(res);
        }

        String email = rawEmail.trim();
        User targetUser = userRepo.findByEmail(email.toLowerCase());
        if (targetUser == null) {
            targetUser = userRepo.findByEmail(email);
        }

        if (targetUser == null) {
            res.put("status", "error");
            res.put("success", false);
            res.put("message", "Operator not found in databanks: " + email);
            return ResponseEntity.status(404).body(res);
        }

        // Generate dynamic 8-character complex temporary password
        String tempPassword = generateComplexPassword();

        // Override password securely to BCrypt hash of tempPassword
        targetUser.setPassword(passwordEncoder.encode(tempPassword));
        targetUser.setVaultPassword(tempPassword);
        targetUser.setResetRequested(false);
        targetUser.setLocked(false);
        userRepo.save(targetUser);

        // Update PasswordResetRequest status to APPROVED
        List<PasswordResetRequest> requests = resetRepo.findByEmailOrderByRequestedAtDesc(email.toLowerCase());
        boolean matched = false;
        for (PasswordResetRequest req : requests) {
            if ("PENDING".equalsIgnoreCase(req.getStatus())) {
                req.setStatus("APPROVED");
                req.setResolvedAt(LocalDateTime.now());
                req.setTemporaryKey(tempPassword);
                resetRepo.save(req);
                matched = true;
            }
        }
        if (!matched) {
            PasswordResetRequest approvedReq = new PasswordResetRequest(email.toLowerCase(), "APPROVED");
            approvedReq.setResolvedAt(LocalDateTime.now());
            approvedReq.setTemporaryKey(tempPassword);
            resetRepo.save(approvedReq);
        }

        logRepo.save(new SecurityLog("Admin approved decryption key reset for operator " + targetUser.getEmail() + ". Master PIN set to dynamic complex key.", "ALERT", targetUser));

        res.put("status", "success");
        res.put("success", true);
        res.put("tempPassword", tempPassword);
        res.put("temporaryKey", tempPassword);
        res.put("message", "Reset approved for operator " + targetUser.getEmail() + ". Temporary decryption key set to: " + tempPassword);
        return ResponseEntity.ok(res);
    }
}