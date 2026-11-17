package com.example.life;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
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

    @Autowired
    private MainController mainController;

    /**
     * Handles secure vault authentication submission via HTTP POST.
     * Prevents master password exposure in query strings.
     * Redirects to 'redirectUrl' if present, or falls back to '/digital-vault-dashboard'.
     */
    @PostMapping("/api/vault/unlock")
    public String unlockVault(@RequestParam(value = "password", required = false) String password,
                              @RequestParam(value = "securityPin", required = false) String securityPin,
                              @RequestParam(value = "redirectUrl", required = false) String redirectUrl,
                              @RequestParam(value = "folder", required = false) String folderParam,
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

        // Resolve target module from redirectUrl
        String targetModule = "FILES";
        if (redirectUrl != null && !redirectUrl.isBlank()) {
            String cleanUrl = redirectUrl.trim();
            if (cleanUrl.contains("/identity")) targetModule = "IDENTITY";
            else if (cleanUrl.contains("/secrets")) targetModule = "SECRETS";
            else if (cleanUrl.contains("/subs")) targetModule = "SUBS";
            else if (cleanUrl.contains("/assets")) targetModule = "ASSETS";
            else if (cleanUrl.contains("/pocket-lawyer")) targetModule = "LAWYER";
            else if (cleanUrl.contains("/digital")) targetModule = "FILES";
        }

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
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", targetModule);
            session.setAttribute("isFakeVault", true);
            logRepo.save(new SecurityLog("Duress Protocol activated: Stealth key override triggered for " + dbUser.getEmail(), "CRIT", dbUser));
            if (redirectUrl != null && !redirectUrl.trim().isEmpty() && !redirectUrl.trim().equals("/digital-vault")) {
                return "redirect:" + redirectUrl.trim();
            }
            if (folderParam != null && !folderParam.trim().isEmpty() && !"ALL".equalsIgnoreCase(folderParam.trim())) {
                if (!dbUser.isPaidCommander() && ("BILL".equalsIgnoreCase(folderParam.trim()) || "PROJECT".equalsIgnoreCase(folderParam.trim()))) {
                    return "redirect:/digital-vault-dashboard?error=subscription_required&feature=" + folderParam.trim().toLowerCase();
                }
                return "redirect:/digital?folder=" + folderParam.trim();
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
                } else if (folderParam != null && !folderParam.isEmpty()) {
                    redirectTarget += "?folder=" + folderParam + "&error=weak_password";
                } else {
                    redirectTarget += "?error=weak_password";
                }
                return "redirect:" + redirectTarget;
            }

            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", targetModule);
            session.setAttribute("isFakeVault", false);
            if (redirectUrl != null && !redirectUrl.trim().isEmpty() && !redirectUrl.trim().equals("/digital-vault")) {
                return "redirect:" + redirectUrl.trim();
            }
            if (folderParam != null && !folderParam.trim().isEmpty() && !"ALL".equalsIgnoreCase(folderParam.trim())) {
                if (!dbUser.isPaidCommander() && ("BILL".equalsIgnoreCase(folderParam.trim()) || "PROJECT".equalsIgnoreCase(folderParam.trim()))) {
                    return "redirect:/digital-vault-dashboard?error=subscription_required&feature=" + folderParam.trim().toLowerCase();
                }
                return "redirect:/digital?folder=" + folderParam.trim();
            }
            return "redirect:/digital-vault-dashboard";
        }

        // On failure: redirect back to vault auth screen with error flag, preserving redirect param
        String redirectTarget = "/digital-vault";
        if (redirectUrl != null && !redirectUrl.isEmpty()) {
            redirectTarget += "?redirect=" + redirectUrl + "&error=invalid";
        } else if (folderParam != null && !folderParam.isEmpty()) {
            redirectTarget += "?folder=" + folderParam + "&error=invalid";
        } else {
            redirectTarget += "?error=invalid";
        }
        return "redirect:" + redirectTarget;
    }

    /**
     * Consolidated Digital Vault GET handler for '/digital', '/digital-vault', and '/digital-vault-dashboard'.
     * Resolves the ambiguous mapping conflict and enforces strict session-based vaultUnlocked check.
     */
    @GetMapping({"/digital", "/digital-vault", "/digital-vault-dashboard"})
    public String digitalVaultView(@RequestParam(name = "folder", required = false) String folder,
                                  @RequestParam(name = "sortBy", required = false, defaultValue = "date") String sortBy,
                                  @RequestParam(name = "redirect", required = false) String redirectParam,
                                  HttpServletRequest request,
                                  HttpSession session,
                                  Model model) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !auth.getPrincipal().equals("anonymousUser")) {
                String email = null;
                Object principal = auth.getPrincipal();
                if (principal instanceof UserDetails) {
                    email = ((UserDetails) principal).getUsername();
                } else if (principal instanceof OAuth2User) {
                    email = ((OAuth2User) principal).getAttribute("email");
                } else {
                    email = auth.getName();
                }
                if (email != null) {
                    user = userRepo.findByEmail(email);
                    if (user != null) {
                        session.setAttribute("loggedInUser", user);
                    }
                }
            }
        }
        if (user == null) return "redirect:/";

        String redirect = redirectParam;
        if (redirect == null || redirect.isBlank()) {
            redirect = request.getParameter("redirect");
        }

        // Prevent self-redirect loop if redirect points back to digital vault
        if (redirect != null) {
            String r = redirect.trim();
            if (r.equals("/digital") || r.equals("/digital-vault") || r.equals("/digital-vault-dashboard")
                    || r.startsWith("/digital?") || r.startsWith("/digital-vault?") || r.startsWith("/digital-vault-dashboard?")) {
                redirect = null;
            }
        }

        String targetModule = "FILES";
        if (redirect != null && !redirect.isBlank()) {
            if (redirect.contains("/identity")) targetModule = "IDENTITY";
            else if (redirect.contains("/secrets")) targetModule = "SECRETS";
            else if (redirect.contains("/subs")) targetModule = "SUBS";
            else if (redirect.contains("/assets")) targetModule = "ASSETS";
            else if (redirect.contains("/pocket-lawyer")) targetModule = "LAWYER";
            else if (redirect.contains("/digital")) targetModule = "FILES";
        }

        String activeModule = (String) session.getAttribute("active_vault_module");
        boolean isModuleMismatch = targetModule != null && !targetModule.equals("FILES")
                && activeModule != null && !activeModule.equals(targetModule);

        boolean isUnlocked = (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked"))
                || Boolean.TRUE.equals(session.getAttribute("vault_unlocked")))
                && !isModuleMismatch;

        User dbUser = userRepo.findById(user.getId()).orElse(user);
        boolean isPaidCommander = dbUser.isPaidCommander();
        model.addAttribute("isPaidCommander", isPaidCommander);

        if (isUnlocked) {
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", "FILES");

            // If a valid redirect exists to a different sub-module (e.g. /digital/identity), forward there
            if (redirect != null && !redirect.isBlank()) {
                return "redirect:" + redirect;
            }

            if (!isPaidCommander && ("BILL".equalsIgnoreCase(folder) || "PROJECT".equalsIgnoreCase(folder))) {
                return "redirect:/digital-vault-dashboard?error=subscription_required&feature=" + folder.toLowerCase();
            }

            mainController.digitalPage(folder, sortBy, null, request, session, model);
            model.addAttribute("isVaultLocked", false);
            model.addAttribute("currentFolder", folder);
            return "digital-vault-folder-view";
        } else {
            mainController.digitalPage(folder, sortBy, redirectParam, request, session, model);
            model.addAttribute("isVaultLocked", true);
            model.addAttribute("currentFolder", folder);
            return "digital-vault";
        }
    }

    /**
     * Dedicated Pocket Lawyer AI gateway supporting vault lock protection.
     */
    @GetMapping("/pocket-lawyer")
    public String pocketLawyer(HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return "redirect:/login";
        User dbUser = userRepo.findById(user.getId()).orElse(user);
        if (!dbUser.hasProAccess()) {
            return "redirect:/subscription?error=upgrade_required&feature=lawyer";
        }
        boolean isUnlocked = Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"));
        if (!isUnlocked) {
            return "redirect:/digital-vault?redirect=/pocket-lawyer";
        }
        return "redirect:/digital-vault?audit=true";
    }

    /**
     * Category routes for Digital Vault:
     * e.g., '/digital-vault/bills', '/digital-vault/images', '/digital-vault/documents', '/digital-vault/codes'
     */
    @GetMapping({"/digital-vault/bills", "/digital/bills"})
    public String vaultBills(HttpSession session, Model model, HttpServletRequest request) {
        if (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"))) {
            User user = (User) session.getAttribute("loggedInUser");
            if (user != null) {
                User dbUser = userRepo.findById(user.getId()).orElse(user);
                if (!dbUser.isPaidCommander()) {
                    return "redirect:/digital-vault-dashboard?error=subscription_required&feature=bill";
                }
            }
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", "FILES");
            mainController.digitalPage("BILL", "date", null, request, session, model);
            model.addAttribute("isVaultLocked", false);
            model.addAttribute("currentFolder", "BILL");
            return "digital-vault-folder-view";
        }
        return "redirect:/digital-vault";
    }

    @GetMapping({"/digital-vault/images", "/digital/images"})
    public String vaultImages(HttpSession session, Model model, HttpServletRequest request) {
        if (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"))) {
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", "FILES");
            mainController.digitalPage("IMAGE", "date", null, request, session, model);
            model.addAttribute("isVaultLocked", false);
            model.addAttribute("currentFolder", "IMAGE");
            return "digital-vault-folder-view";
        }
        return "redirect:/digital-vault";
    }

    @GetMapping({"/digital-vault/documents", "/digital/documents"})
    public String vaultDocuments(HttpSession session, Model model, HttpServletRequest request) {
        if (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"))) {
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", "FILES");
            mainController.digitalPage("DOCUMENT", "date", null, request, session, model);
            model.addAttribute("isVaultLocked", false);
            model.addAttribute("currentFolder", "DOCUMENT");
            return "digital-vault-folder-view";
        }
        return "redirect:/digital-vault";
    }

    @GetMapping({"/digital-vault/codes", "/digital-vault/code", "/digital/codes", "/digital/code"})
    public String vaultCodes(HttpSession session, Model model, HttpServletRequest request) {
        if (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"))) {
            User user = (User) session.getAttribute("loggedInUser");
            if (user != null) {
                User dbUser = userRepo.findById(user.getId()).orElse(user);
                if (!dbUser.isPaidCommander()) {
                    return "redirect:/digital-vault-dashboard?error=subscription_required&feature=project";
                }
            }
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", "FILES");
            mainController.digitalPage("PROJECT", "date", null, request, session, model);
            model.addAttribute("isVaultLocked", false);
            model.addAttribute("currentFolder", "PROJECT");
            return "digital-vault-folder-view";
        }
        return "redirect:/digital-vault";
    }

    @GetMapping({"/digital-vault/identity-docs", "/digital-vault/id-docs", "/digital/identity-docs", "/digital/id-docs"})
    public String vaultIdDocs(HttpSession session, Model model, HttpServletRequest request) {
        if (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"))) {
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", "FILES");
            mainController.digitalPage("IDENTITY", "date", null, request, session, model);
            model.addAttribute("isVaultLocked", false);
            model.addAttribute("currentFolder", "IDENTITY");
            return "digital-vault-folder-view";
        }
        return "redirect:/digital-vault";
    }

    @GetMapping({"/digital-vault/all", "/digital/all"})
    public String vaultAll(HttpSession session, Model model, HttpServletRequest request) {
        if (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"))) {
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", "FILES");
            mainController.digitalPage(null, "date", null, request, session, model);
            model.addAttribute("isVaultLocked", false);
            model.addAttribute("currentFolder", "ALL");
            return "digital-vault-folder-view";
        }
        return "redirect:/digital-vault";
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
