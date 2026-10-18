package com.example.life;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Controller
public class VaultController {

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private SecurityLogRepository logRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    /**
     * Handles secure vault authentication submission via HTTP POST.
     * Prevents master password exposure in query strings.
     * Redirects to 'redirectUrl' if present, or falls back to '/digital-vault-dashboard'.
     */
    @PostMapping("/api/vault/unlock")
    public String unlockVault(@RequestParam(value = "password", required = false) String password,
                              @RequestParam(value = "securityPin", required = false) String securityPin,
                              @RequestParam(value = "redirectUrl", required = false) String redirectUrl,
                              HttpSession session,
                              Authentication authentication,
                              Model model) {
        // Resolve authenticated user from session or Spring Security context
        User sessionUser = (User) session.getAttribute("loggedInUser");
        if (sessionUser == null && authentication != null && authentication.isAuthenticated()) {
            String email = null;
            Object principal = authentication.getPrincipal();
            if (principal instanceof UserDetails) {
                email = ((UserDetails) principal).getUsername();
            } else if (principal instanceof OAuth2User) {
                email = ((OAuth2User) principal).getAttribute("email");
            } else {
                email = authentication.getName();
            }
            if (email != null) {
                sessionUser = userRepo.findByEmail(email);
                if (sessionUser != null) {
                    session.setAttribute("loggedInUser", sessionUser);
                }
            }
        }

        if (sessionUser == null) {
            return "redirect:/login";
        }

        User dbUser = userRepo.findById(sessionUser.getId()).orElse(sessionUser);
        String pin = password != null && !password.isBlank() ? password : securityPin;
        if (pin == null) pin = "";
        pin = pin.trim();

        // --- DURESS PROTOCOL INTERCEPTOR ---
        boolean isDuress = false;
        if (pin.matches("^(\\d)\\1{3}$")) {
            isDuress = true;
        } else if (dbUser.getCustomDuressKeyHash() != null && !dbUser.getCustomDuressKeyHash().isBlank()) {
            try {
                if (passwordEncoder != null && passwordEncoder.matches(pin, dbUser.getCustomDuressKeyHash())) {
                    isDuress = true;
                }
            } catch (Exception ignored) {}
        }

        if (isDuress) {
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("isFakeVault", true);
            logRepo.save(new SecurityLog("Duress Protocol activated: Stealth key override triggered for " + dbUser.getEmail(), "CRIT", dbUser));
            if (redirectUrl != null && !redirectUrl.trim().isEmpty()) {
                return "redirect:" + redirectUrl.trim();
            }
            return "redirect:/digital-vault-dashboard";
        }

        boolean isMatch = checkVaultPinMatch(pin, dbUser);

        if (isMatch) {
            // ENFORCE STRONG OR ULTRA STRONG PASSWORD REQUIREMENT FOR DIGITAL VAULT ACCESS:
            if (!PasswordSecurityUtil.isStrongOrUltraStrong(pin)) {
                String redirectTarget = "/digital-vault";
                if (redirectUrl != null && !redirectUrl.isEmpty()) {
                    redirectTarget += "?redirect=" + redirectUrl + "&error=weak_password";
                } else {
                    redirectTarget += "?error=weak_password";
                }
                return "redirect:" + redirectTarget;
            }

            session.setAttribute("vault_unlocked", true);
            session.setAttribute("isFakeVault", false);
            if (redirectUrl != null && !redirectUrl.trim().isEmpty()) {
                return "redirect:" + redirectUrl.trim();
            }
            return "redirect:/digital-vault-dashboard";
        }

        // On failure: redirect back to vault auth screen with error flag, preserving redirect param
        String redirectTarget = "/digital-vault";
        if (redirectUrl != null && !redirectUrl.isEmpty()) {
            redirectTarget += "?redirect=" + redirectUrl + "&error=invalid";
        } else {
            redirectTarget += "?error=invalid";
        }
        return "redirect:" + redirectTarget;
    }

    /**
     * Default vault dashboard redirect mapping.
     */
    @GetMapping("/digital-vault-dashboard")
    public String vaultDashboard(HttpSession session) {
        return "redirect:/digital-vault";
    }

    /**
     * Dedicated Pocket Lawyer AI gateway supporting vault lock protection.
     */
    @GetMapping("/pocket-lawyer")
    public String pocketLawyer(HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "redirect:/login";
        if (!user.hasPremiumAccess(SubscriptionTier.PRO_COMMANDER)) {
            return "redirect:/subscription?error=upgrade_required&feature=lawyer";
        }
        if (!Boolean.TRUE.equals(session.getAttribute("vault_unlocked"))) {
            return "redirect:/digital-vault?redirect=/pocket-lawyer";
        }
        return "redirect:/digital-vault?audit=true";
    }

    @GetMapping("/identity")
    public String identityShortcut() {
        return "redirect:/digital/identity";
    }

    @GetMapping("/secrets")
    public String secretsShortcut() {
        return "redirect:/digital/secrets";
    }

    @GetMapping("/subs")
    public String subsShortcut() {
        return "redirect:/digital/subs";
    }

    @GetMapping("/assets")
    public String assetsShortcut() {
        return "redirect:/digital/assets";
    }

    private boolean checkVaultPinMatch(String pin, User dbUser) {
        if (pin == null || pin.isEmpty() || dbUser == null) {
            return false;
        }

        // 1. Check account password
        if (isPasswordEquivalent(pin, dbUser.getPassword())) {
            return true;
        }

        // 2. Check vaultPassword if present
        if (dbUser.getVaultPassword() != null && !dbUser.getVaultPassword().isBlank()) {
            if (isPasswordEquivalent(pin, dbUser.getVaultPassword())) {
                return true;
            }
        }

        // 3. Check adminPassword if present (crucial for admin accounts)
        if (dbUser.getAdminPassword() != null && !dbUser.getAdminPassword().isBlank()) {
            if (isPasswordEquivalent(pin, dbUser.getAdminPassword())) {
                return true;
            }
        }

        return false;
    }

    private boolean isPasswordEquivalent(String rawPin, String storedHashOrPlain) {
        if (storedHashOrPlain == null || storedHashOrPlain.isBlank() || rawPin == null) {
            return false;
        }
        String stored = storedHashOrPlain.trim();
        if (stored.equals(rawPin)) {
            return true;
        }
        if (stored.equals("{noop}" + rawPin) || stored.equals("{bcrypt}" + rawPin)) {
            return true;
        }
        String hash = stored;
        if (hash.startsWith("{noop}")) {
            return hash.substring(6).equals(rawPin);
        }
        if (hash.startsWith("{bcrypt}")) {
            hash = hash.substring(8);
        }
        if (hash.startsWith("$2a$") || hash.startsWith("$2b$") || hash.startsWith("$2y$")) {
            try {
                if (passwordEncoder != null && passwordEncoder.matches(rawPin, hash)) {
                    return true;
                }
            } catch (Exception ignored) {}
        }
        return false;
    }
}
