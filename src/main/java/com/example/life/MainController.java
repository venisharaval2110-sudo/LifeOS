package com.example.life;

import org.springframework.web.multipart.MultipartFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.util.StringUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.Principal;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

@Controller
public class MainController {

    @Autowired private UserRepository userRepo;
    @Autowired private DocumentRepository docRepo;
    @Autowired private DocumentService docService;
    @Autowired private SecurityLogRepository logRepo;
    @Autowired private IdentityCardRepository cardRepo;
    @Autowired private CredentialRepository credRepo;
    @Autowired private SubscriptionRepository subRepo;
    @Autowired private PhysicalAssetRepository assetRepo;
    @Autowired private NoteRepository noteRepo;
    @Autowired private LegacyProtocolService legacyService;
    @Autowired private OcrService ocrService;
    @Autowired private FeatureAccessService featureAccessService;
    @Autowired private LegalContractAgentService legalAgentService;
    @Autowired private LegalContractService legalContractService;
    @Autowired private VaultSearchService vaultSearchService;
    @Autowired private FinancialService financialService;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @Autowired private RateLimitingService rateLimiter;



    @ModelAttribute
    public void addGlobalStorage(HttpSession session, org.springframework.ui.Model model) {
        session.removeAttribute("adminUnlocked");
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            Long totalSizeBytes = docRepo.getTotalStorageUsed(user.getId());
            if (totalSizeBytes == null) totalSizeBytes = 0L;
            double percentUsed = (totalSizeBytes / (1024.0 * 1024.0 * 1024.0) / 10.0) * 100;
            String storageDisplay = String.format("%.2f MB", totalSizeBytes / (1024.0 * 1024.0));
            model.addAttribute("globalStoragePercent", String.format("%.1f", percentUsed));
            model.addAttribute("globalStoragePercentRaw", percentUsed);
            model.addAttribute("globalStorageDisplay", storageDisplay);
        } else {
            model.addAttribute("globalStoragePercent", "0.0");
            model.addAttribute("globalStoragePercentRaw", 0.0);
            model.addAttribute("globalStorageDisplay", "0.00 MB");
        }
    }

    @ModelAttribute
    public void syncSession(HttpSession session, Authentication authentication) {
        if (session.getAttribute("loggedInUser") == null && authentication != null && authentication.isAuthenticated()) {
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
                User user = userRepo.findByEmail(email);
                if (user != null) {
                    session.setAttribute("loggedInUser", user);
                }
            }
        }
    }

    private static final java.util.regex.Pattern PASSWORD_PATTERN =
            java.util.regex.Pattern.compile("^(?=.*[a-z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{6,}$");

    @GetMapping("/") public String loginPage() { return "login"; }
    @GetMapping("/register") public String registerPage() { return "register"; }

    @PostMapping("/register")
    public String registerUser(
            @RequestParam("email") String email,
            @RequestParam(value="password", required=false) String password,
            @RequestParam(value="fullName", required=false) String fullName,
            @RequestParam(value="action", required=false, defaultValue="register") String action) {

        if ("request_reset".equals(action)) {
            User user = userRepo.findByEmail(email);
            if (user != null) { user.setResetRequested(true); userRepo.save(user); }
            return "redirect:/?reset_requested=true";
        }

        if ("check_status".equals(action)) {
            User user = userRepo.findByEmail(email);
            if (user != null) {
                if ("0000".equals(user.getPassword())) return "redirect:/?status=approved";
                else if (user.isResetRequested()) return "redirect:/?status=pending";
            }
            return "redirect:/?status=none";
        }

        String rawPassword = password != null ? password.trim() : "";
        if (!PASSWORD_PATTERN.matcher(rawPassword).matches()) {
            return "redirect:/register?error=weak_password";
        }

        if (userRepo.findByEmail(email) == null) {
            User newUser = new User();
            newUser.setEmail(email);
            newUser.setPassword(passwordEncoder.encode(rawPassword));
            newUser.setVaultPassword(rawPassword);
            newUser.setRole("ROLE_USER");
            newUser.setSubscriptionTier(SubscriptionTier.FREE);
            newUser.setTrialExpirationDate(LocalDateTime.now().plusDays(7));
            newUser.setLocked(false);
            newUser.setActive(true);
            newUser.setResetRequested(false);
            userRepo.save(newUser);
            if (fullName != null && !fullName.trim().isEmpty()) {
                newUser.setName(fullName.trim());
                userRepo.save(newUser);
            }
            return "redirect:/login?registered=true";
        }
        return "redirect:/register?error=email_exists";
    }

    @GetMapping("/lockdown")
    public String lockdownPage() {
        return "lockdown";
    }

    @GetMapping("/lockVault")
    public String lockVault(HttpSession session) {
        session.removeAttribute("vaultUnlocked");
        session.removeAttribute("vault_unlocked");
        session.removeAttribute("active_vault_module");
        session.removeAttribute("isFakeVault");
        return "redirect:/dashboard";
    }

    @PostMapping("/api/vault/deadman-config")
    @ResponseBody
    public ResponseEntity<?> saveDeadmanConfig(
            @RequestParam(value = "failsafeEnabled", required = false) Object failsafeEnabledParam,
            @RequestParam(value = "heirEmail", required = false) String heirEmail,
            @RequestParam(value = "triggerDays", required = false) Integer triggerDays,
            @RequestParam(value = "vaultPassword", required = false) String vaultPassword,
            HttpSession session) {

        User sessionUser = (User) session.getAttribute("loggedInUser");
        if (sessionUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("success", false, "error", "User session expired."));
        }

        User dbUser = userRepo.findById(sessionUser.getId()).orElse(null);
        if (dbUser == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("success", false, "error", "User not found."));
        }

        boolean isEnabled = false;
        if (failsafeEnabledParam != null) {
            String val = failsafeEnabledParam.toString().trim();
            isEnabled = "true".equalsIgnoreCase(val) || "on".equalsIgnoreCase(val) || "1".equals(val);
        }

        if (!dbUser.hasDeadmanAccess()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "success", false,
                "error", "You do not have an active subscription to use this feature. Please subscribe to use this functionality.",
                "subscriptionRequired", true
            ));
        }

        dbUser.setFailsafeEnabled(isEnabled);
        if (heirEmail != null && !heirEmail.trim().isEmpty()) {
            dbUser.setHeirEmail(heirEmail.trim());
        }
        if (triggerDays != null) {
            dbUser.setTriggerDays(triggerDays);
        } else if (dbUser.getTriggerDays() == null) {
            dbUser.setTriggerDays(90);
        }
        if (vaultPassword != null && !vaultPassword.trim().isEmpty()) {
            String rawVPass = vaultPassword.trim();
            if (PasswordSecurityUtil.isStrongOrUltraStrong(rawVPass)) {
                dbUser.setVaultPassword(rawVPass);
            }
        }
        dbUser.setLastActiveDate(LocalDateTime.now());

        userRepo.save(dbUser);
        session.setAttribute("loggedInUser", dbUser);

        Map<String, Object> resp = new HashMap<>();
        resp.put("success", true);
        resp.put("enabled", dbUser.isFailsafeEnabled());
        resp.put("heirEmail", dbUser.getHeirEmail());
        resp.put("triggerDays", dbUser.getTriggerDays());
        resp.put("status", dbUser.isFailsafeEnabled() ? "ARMED" : "STANDBY");
        resp.put("message", isEnabled ? "Deadman Switch ARMED successfully." : "Deadman Switch placed on STANDBY.");

        return ResponseEntity.ok(resp);
    }

    @RequestMapping(value = "/api/vault/deadman-test", method = {RequestMethod.GET, RequestMethod.POST})
    @ResponseBody
    public ResponseEntity<?> testDeadmanTrigger(
            @RequestParam(value = "heirEmail", required = false) String heirEmail,
            @RequestParam(value = "vaultPassword", required = false) String vaultPassword,
            HttpSession session) {

        User sessionUser = (User) session.getAttribute("loggedInUser");
        if (sessionUser == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("success", false, "error", "User session expired."));
        }

        User dbUser = userRepo.findById(sessionUser.getId()).orElse(null);
        if (dbUser == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("success", false, "error", "User not found."));
        }

        if (!dbUser.hasDeadmanAccess()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of(
                "success", false,
                "error", "You do not have an active subscription to use this feature. Please subscribe to use this functionality.",
                "subscriptionRequired", true
            ));
        }

        if (vaultPassword != null && !vaultPassword.trim().isEmpty()) {
            String rawVPass = vaultPassword.trim();
            if (PasswordSecurityUtil.isStrongOrUltraStrong(rawVPass)) {
                dbUser.setVaultPassword(rawVPass);
                userRepo.save(dbUser);
                session.setAttribute("loggedInUser", dbUser);
            }
        }

        String targetEmail = (heirEmail != null && !heirEmail.trim().isEmpty()) ? heirEmail.trim() : dbUser.getHeirEmail();
        if (targetEmail == null || targetEmail.trim().isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "error", "Please configure or provide a valid Heir Email first."));
        }

        try {
            legacyService.sendTestLegacyEmail(dbUser, targetEmail);
            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Simulated breach signal sent to " + targetEmail + "! Check inbox."
            ));
        } catch (org.springframework.mail.MailAuthenticationException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                "success", false,
                "error", "Authentication failed. Check SMTP App Password."
            ));
        } catch (org.springframework.mail.MailException e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                "success", false,
                "error", "Mail transmission error: " + (e.getMessage() != null ? e.getMessage() : "SMTP error occurred.")
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of(
                "success", false,
                "error", "Transmission failed: " + e.getMessage()
            ));
        }
    }
    @GetMapping("/vault-lock") public String vl(HttpSession s) { return s.getAttribute("loggedInUser")==null ? "redirect:/" : "redirect:/digital-vault"; }

        @PostMapping("/api/verifyVaultPin")
    @ResponseBody
    public java.util.Map<String, Boolean> verifyVaultPin(@RequestParam("pin") String pin, HttpSession session) {
        java.util.Map<String, Boolean> response = new java.util.HashMap<>();
        User sessionUser = (User) session.getAttribute("loggedInUser");
        if (sessionUser == null) {
            response.put("success", false);
            return response;
        }
        User dbUser = userRepo.findById(sessionUser.getId()).orElse(sessionUser);
        String realPass = dbUser.getPassword() != null ? dbUser.getPassword().trim() : "";
        boolean isMatch = false;
        if (realPass.equals(pin)) {
            isMatch = true;
        } else if (realPass.startsWith("$2a$")) {
            try {
                org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder encoder = new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
                if (encoder.matches(pin, realPass)) isMatch = true;
            } catch(Exception e) {}
        } else if (realPass.equals("{noop}" + pin) || realPass.equals("{bcrypt}" + pin)) {
            isMatch = true;
        }
        response.put("success", isMatch);
        return response;
    }

    @GetMapping({"/api/vault/download/{fileName:.+}", "/api/vault/download/{fileName}"})
    @ResponseBody
    public ResponseEntity<?> downloadVaultFile(@PathVariable("fileName") String fileName, HttpSession session, Authentication authentication) {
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
            return ResponseEntity.notFound().build();
        }

        try {
            String decodedName = fileName;
            try {
                decodedName = URLDecoder.decode(fileName, StandardCharsets.UTF_8);
            } catch (Exception ignored) {}

            // PATH TRAVERSAL DEFENSE: Block any directory traversal tokens
            if (fileName.contains("..") || decodedName.contains("..") ||
                fileName.contains("/") || fileName.contains("\\") ||
                decodedName.contains("/") || decodedName.contains("\\") ||
                fileName.contains("%2e") || fileName.contains("%2E")) {
                return ResponseEntity.badRequest().build();
            }

            // Step 1: Query DocumentRepository for the file matching both fileName and user ID
            List<Document> userDocs = docRepo.findByUserId(sessionUser.getId());
            Document document = null;

            // Priority 1: Exact matches
            for (Document d : userDocs) {
                if (d.getFileName() != null) {
                    String dbName = d.getFileName();
                    if (dbName.equalsIgnoreCase(decodedName) || dbName.equalsIgnoreCase(fileName)) {
                        document = d;
                        break;
                    }
                }
            }

            // Priority 2: UUID suffix/prefix matching
            if (document == null) {
                for (Document d : userDocs) {
                    if (d.getFileName() != null) {
                        String dbName = d.getFileName().toLowerCase();
                        String decLower = decodedName.toLowerCase();
                        String rawLower = fileName.toLowerCase();
                        if (dbName.endsWith("_" + decLower) || decLower.endsWith("_" + dbName) ||
                            dbName.endsWith("_" + rawLower) || rawLower.endsWith("_" + dbName) ||
                            dbName.contains(decLower) || decLower.contains(dbName)) {
                            document = d;
                            break;
                        }
                    }
                }
            }

            // Priority 3: Match without extension
            if (document == null) {
                String baseDec = decodedName.contains(".") ? decodedName.substring(0, decodedName.lastIndexOf('.')) : decodedName;
                for (Document d : userDocs) {
                    if (d.getFileName() != null) {
                        String dbName = d.getFileName();
                        String baseDb = dbName.contains(".") ? dbName.substring(0, dbName.lastIndexOf('.')) : dbName;
                        if (baseDb.equalsIgnoreCase(baseDec) || baseDb.toLowerCase().endsWith("_" + baseDec.toLowerCase())) {
                            document = d;
                            break;
                        }
                    }
                }
            }

            // Check if it's a generated bill report PDF
            boolean isGeneratedBillReport = decodedName.startsWith("bills_report_" + sessionUser.getId() + "_")
                                         || fileName.startsWith("bills_report_" + sessionUser.getId() + "_");

            // Step 3: Handle missing files gracefully - return proper 404
            if (document == null && !isGeneratedBillReport) {
                return ResponseEntity.notFound().build();
            }

            // Locate file binary data
            String targetFileName = (document != null && document.getFileName() != null) ? document.getFileName() : decodedName;
            List<Path> searchCandidates = new ArrayList<>();
            searchCandidates.add(Paths.get("uploads", targetFileName));
            searchCandidates.add(Paths.get("uploads", decodedName));
            searchCandidates.add(Paths.get("uploads", fileName));
            searchCandidates.add(Paths.get("src/main/resources/static/uploads/vault", targetFileName));
            searchCandidates.add(Paths.get("src/main/resources/static/uploads/vault", decodedName));
            searchCandidates.add(Paths.get("src/main/resources/static/uploads/vault", fileName));
            searchCandidates.add(Paths.get("src/main/resources/static/uploads", targetFileName));
            searchCandidates.add(Paths.get("src/main/resources/static/uploads", decodedName));
            searchCandidates.add(Paths.get("src/main/resources/static/uploads", fileName));
            searchCandidates.add(Paths.get("src/main/resources/static/downloads", targetFileName));
            searchCandidates.add(Paths.get("src/main/resources/static/downloads", decodedName));
            searchCandidates.add(Paths.get("src/main/resources/static/downloads", fileName));
            searchCandidates.add(Paths.get(System.getProperty("java.io.tmpdir"), targetFileName));
            searchCandidates.add(Paths.get(System.getProperty("java.io.tmpdir"), decodedName));
            searchCandidates.add(Paths.get(System.getProperty("java.io.tmpdir"), fileName));

            Path targetPath = null;
            for (Path candidate : searchCandidates) {
                if (Files.exists(candidate) && Files.isReadable(candidate) && !Files.isDirectory(candidate)) {
                    targetPath = candidate;
                    break;
                }
            }

            if (targetPath == null) {
                for (String dirStr : List.of("uploads", "src/main/resources/static/uploads/vault", "src/main/resources/static/uploads", "src/main/resources/static/downloads")) {
                    Path dir = Paths.get(dirStr);
                    if (Files.exists(dir) && Files.isDirectory(dir)) {
                        try (var stream = Files.list(dir)) {
                            final String searchTarget = targetFileName.toLowerCase();
                            Optional<Path> found = stream
                                .filter(p -> !Files.isDirectory(p))
                                .filter(p -> {
                                    String name = p.getFileName().toString().toLowerCase();
                                    return name.equals(searchTarget) || name.endsWith("_" + searchTarget) || name.endsWith(searchTarget);
                                })
                                .findFirst();
                            if (found.isPresent()) {
                                targetPath = found.get();
                                break;
                            }
                        } catch (Exception ignored) {}
                    }
                }
            }

            if (targetPath == null) {
                return ResponseEntity.notFound().build();
            }

            // Step 2: Stream binary data via UrlResource to avoid heap exhaustion
            long fileLength = Files.size(targetPath);
            Resource fileResource = new UrlResource(targetPath.toUri());

            String downloadFileName = (document != null && document.getFileName() != null) ? document.getFileName() : targetPath.getFileName().toString();

            MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
            String lower = downloadFileName.toLowerCase();
            if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
                mediaType = MediaType.IMAGE_JPEG;
            } else if (lower.endsWith(".png")) {
                mediaType = MediaType.IMAGE_PNG;
            } else if (lower.endsWith(".gif")) {
                mediaType = MediaType.IMAGE_GIF;
            } else if (lower.endsWith(".webp")) {
                mediaType = MediaType.parseMediaType("image/webp");
            } else if (lower.endsWith(".svg")) {
                mediaType = MediaType.parseMediaType("image/svg+xml");
            } else if (lower.endsWith(".pdf")) {
                mediaType = MediaType.APPLICATION_PDF;
            } else if (lower.endsWith(".html") || lower.endsWith(".htm")) {
                mediaType = MediaType.TEXT_HTML;
            } else if (lower.endsWith(".txt")) {
                mediaType = MediaType.TEXT_PLAIN;
            } else {
                try {
                    String probed = Files.probeContentType(targetPath);
                    if (probed != null && !probed.isBlank()) {
                        mediaType = MediaType.parseMediaType(probed);
                    }
                } catch (Exception ignored) {}
            }

            return ResponseEntity.ok()
                    .contentType(mediaType)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + downloadFileName + "\"")
                    .contentLength(fileLength)
                    .body(fileResource);

        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.notFound().build();
        }
    }

    @PostMapping("/api/vault/verify-password")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> verifyVaultPassword(@RequestBody Map<String, String> request, HttpSession session, Authentication authentication) {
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
        if (sessionUser == null) return ResponseEntity.status(401).body(Map.of("success", false));

        User dbUser = userRepo.findById(sessionUser.getId()).orElse(sessionUser);
        String pin = request.get("password");
        if (pin == null || pin.isBlank()) {
            pin = request.get("pin");
        }
        if (pin == null) pin = "";
        pin = pin.trim();

        // Determine destination target module
        String redirectUrl = request.get("redirectUrl");
        if (redirectUrl == null) redirectUrl = request.get("destination");
        String module = request.get("module");

        String targetModule = "FILES";
        if (module != null && !module.isBlank()) {
            targetModule = module;
        } else if (redirectUrl != null && !redirectUrl.isBlank()) {
            if (redirectUrl.contains("/identity")) targetModule = "IDENTITY";
            else if (redirectUrl.contains("/secrets")) targetModule = "SECRETS";
            else if (redirectUrl.contains("/subs")) targetModule = "SUBS";
            else if (redirectUrl.contains("/assets")) targetModule = "ASSETS";
            else if (redirectUrl.contains("/pocket-lawyer")) targetModule = "LAWYER";
            else if (redirectUrl.contains("/digital")) targetModule = "FILES";
        }

        // --- DURESS PROTOCOL INTERCEPTOR ---
        // Condition 1: Universal fallback pattern (any 4 repeating digits: 0000, 1111, 7777, etc.)
        // Condition 2: Custom user-defined stealth key matching customDuressKeyHash
        boolean isDuress = false;
        if (pin.matches("^(\\d)\\1{3}$")) {
            isDuress = true;
        } else if (dbUser.getCustomDuressKeyHash() != null && !dbUser.getCustomDuressKeyHash().isBlank()) {
            try {
                if (passwordEncoder.matches(pin, dbUser.getCustomDuressKeyHash())) {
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
            return ResponseEntity.ok(Map.of("success", true));
        }

        boolean isMatch = checkVaultPinMatch(pin, dbUser);

        if (isMatch) {
            // ENFORCE STRONG OR ULTRA STRONG PASSWORD REQUIREMENT FOR DIGITAL VAULT ACCESS:
            if (!PasswordSecurityUtil.isStrongOrUltraStrong(pin)) {
                return ResponseEntity.ok(Map.of("success", false, "error", "WEAK_PASSWORD", "message", "Strong or Ultra Strong password required to access Digital Vault."));
            }
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", targetModule);
            session.setAttribute("isFakeVault", false);
            return ResponseEntity.ok(Map.of("success", true));
        }

        return ResponseEntity.ok(Map.of("success", false));
    }

    @PostMapping("/api/vault/lock")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> lockVaultApi(HttpSession session) {
        if (session != null) {
            session.removeAttribute("vaultUnlocked");
            session.removeAttribute("vault_unlocked");
            session.removeAttribute("active_vault_module");
            session.removeAttribute("isFakeVault");
            session.setAttribute("vault_unlocked", false);
            session.setAttribute("vaultUnlocked", false);
        }
        return ResponseEntity.ok(Map.of("success", true));
    }

    @PostMapping("/unlockVault")
    public String unlockVault(@RequestParam("securityPin") String securityPin, HttpSession session, Model model) {
        User sessionUser = (User) session.getAttribute("loggedInUser");
        if (sessionUser == null) return "redirect:/";

        User dbUser = userRepo.findById(sessionUser.getId()).orElse(sessionUser);
        String pin = securityPin != null ? securityPin.trim() : "";

        // --- DURESS PROTOCOL INTERCEPTOR ---
        boolean isDuress = false;
        if (pin.matches("^(\\d)\\1{3}$")) {
            isDuress = true;
        } else if (dbUser.getCustomDuressKeyHash() != null && !dbUser.getCustomDuressKeyHash().isBlank()) {
            try {
                if (passwordEncoder.matches(pin, dbUser.getCustomDuressKeyHash())) {
                    isDuress = true;
                }
            } catch (Exception ignored) {}
        }

        if (isDuress) {
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", "FILES");
            session.setAttribute("isFakeVault", true);
            logRepo.save(new SecurityLog("Duress Protocol activated: Stealth key override triggered for " + dbUser.getEmail(), "CRIT", dbUser));
            return "redirect:/digital";
        }

        boolean isMatch = checkVaultPinMatch(pin, dbUser);

        if (isMatch) {
            // ENFORCE STRONG OR ULTRA STRONG PASSWORD REQUIREMENT FOR DIGITAL VAULT ACCESS:
            if (!PasswordSecurityUtil.isStrongOrUltraStrong(pin)) {
                model.addAttribute("error", "Access Denied: Strong or Ultra Strong password required.");
                return "vault_lock";
            }
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", "FILES");
            session.setAttribute("isFakeVault", false);
            return "redirect:/digital";
        }


        model.addAttribute("error", "Invalid Password");
        return "vault_lock";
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

    @GetMapping("/dashboard")
    public String dashboardPage(HttpSession session, Model model) {
        User u = (User) session.getAttribute("loggedInUser");
        if(u==null) return "redirect:/";
        session.removeAttribute("vaultUnlocked");
        session.removeAttribute("vault_unlocked");
        session.removeAttribute("active_vault_module");
        session.removeAttribute("isFakeVault");

        User dbUser = userRepo.findById(u.getId()).orElse(null);
        boolean hasDeadmanAccess = dbUser != null && dbUser.hasDeadmanAccess();
        if (dbUser != null) {
            dbUser.setLastActiveDate(LocalDateTime.now());
            if (!hasDeadmanAccess && dbUser.isFailsafeEnabled()) {
                dbUser.setFailsafeEnabled(false);
            }
            userRepo.save(dbUser);
            session.setAttribute("loggedInUser", dbUser);
        }
        model.addAttribute("hasDeadmanAccess", hasDeadmanAccess);

        List<IdentityCard> cards = cardRepo.findByUserId(u.getId());
        List<Subscription> subs = subRepo.findByUserId(u.getId());
        List<PhysicalAsset> assets = assetRepo.findByUserId(u.getId());

        List<String> expiryAlerts = new java.util.ArrayList<>();
        java.time.LocalDate today = java.time.LocalDate.now();

        long subsDueSoon = 0;
        for (Subscription s : subs) {
            if (s.getNextBillingDate() != null) {
                long daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, s.getNextBillingDate());
                if (daysLeft >= 0 && daysLeft <= 7) subsDueSoon++;
                if (daysLeft < 0) expiryAlerts.add("Subscription [" + s.getServiceName() + "] billing overdue by " + Math.abs(daysLeft) + " days!");
                else if (daysLeft <= 3) expiryAlerts.add("Subscription [" + s.getServiceName() + "] billing is due in " + daysLeft + " days");
            }
        }

        for (IdentityCard c : cards) {
            if (c.getExpiryDate() != null && !c.getExpiryDate().isEmpty()) {
                try {
                    java.time.LocalDate exp = java.time.LocalDate.parse(c.getExpiryDate());
                    long daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, exp);
                    if (daysLeft < 0) expiryAlerts.add("Identity Card [" + c.getCardName() + "] EXPIRED!");
                } catch (Exception e) {}
            }
        }

        double totalNetWorth = financialService.selectTotalNetWorth(assets);
        double monthlyBurnRate = financialService.selectMonthlyBurn(subs);
        List<Document> allDocs = docRepo.findByUserId(u.getId());
        int vaultFiles = allDocs.size();
        int encryptedFiles = vaultFiles;
        int credentialCount = credRepo.findByUserId(u.getId()).size();

        java.util.Map<String, Double> monthlySpend = new java.util.LinkedHashMap<>();
        java.time.format.DateTimeFormatter formatter = java.time.format.DateTimeFormatter.ofPattern("MMM");
        for (int i = 5; i >= 0; i--) monthlySpend.put(java.time.LocalDate.now().minusMonths(i).format(formatter), 0.0);
        List<Document> bills = docRepo.findByUserIdAndCategory(u.getId(), "BILL");
        for (Document doc : bills) {
            java.time.LocalDateTime targetDate = doc.getDueDate() != null ? doc.getDueDate().atStartOfDay() : doc.getUploadTime();
            if (targetDate != null && (doc.getStatus() == null || !doc.getStatus().equals("PAID")) && doc.getAmount() != null) {
                String monthKey = targetDate.format(formatter);
                if (monthlySpend.containsKey(monthKey)) {
                    monthlySpend.put(monthKey, monthlySpend.get(monthKey) + doc.getAmount());
                }
            }
        }

        model.addAttribute("expiryAlerts", expiryAlerts);
        model.addAttribute("pendingBills", docRepo.countPendingBills(u.getId()));
        model.addAttribute("globalBroadcast", AdminController.globalBroadcast);
        model.addAttribute("totalNetWorth", totalNetWorth);
        model.addAttribute("monthlyBurnRate", monthlyBurnRate);
        model.addAttribute("activeSubscriptions", financialService.selectActiveSubscriptionCount(subs));
        model.addAttribute("subsDueSoon", subsDueSoon);
        model.addAttribute("vaultFiles", vaultFiles);
        model.addAttribute("encryptedFiles", encryptedFiles);
        model.addAttribute("identityCount", cards.size());
        model.addAttribute("credentialCount", credentialCount);
        model.addAttribute("subscriptionCount", subs.size());
        model.addAttribute("assetCount", assets.size());
        model.addAttribute("chartLabels", monthlySpend.keySet());
        model.addAttribute("chartData", monthlySpend.values());
        model.addAttribute("recentBills", bills.stream().limit(5).collect(java.util.stream.Collectors.toList()));
        model.addAttribute("upcomingSubs", subs.stream().filter(s -> s.getNextBillingDate() != null).sorted((a,b) -> a.getNextBillingDate().compareTo(b.getNextBillingDate())).limit(5).collect(java.util.stream.Collectors.toList()));

        Long totalSizeBytes = docRepo.getTotalStorageUsed(u.getId());
        if (totalSizeBytes == null) totalSizeBytes = 0L;
        String storageDisplay = String.format("%.2f MB", totalSizeBytes / (1024.0 * 1024.0));
        model.addAttribute("storageDisplay", storageDisplay);
        double percentUsed = (totalSizeBytes / (1024.0 * 1024.0 * 1024.0) / 10.0) * 100;
        model.addAttribute("percentUsed", percentUsed);


                int sysIssueCount = expiryAlerts.size();
        if (percentUsed >= 95.0) sysIssueCount++;
        String sysStatTitle = (sysIssueCount == 0) ? "All Systems Operational" : (sysIssueCount + " Alerts Active");
        String sysStatColor = (sysIssueCount == 0) ? "#34E5B0" : (sysIssueCount <= 2 ? "#FBBF54" : "#FF5468");
        String sysStatRgba = (sysIssueCount == 0) ? "rgba(52,229,176,.18)" : (sysIssueCount <= 2 ? "rgba(251,191,84,.18)" : "rgba(255,84,104,.18)");
        model.addAttribute("sysStatTitle", sysStatTitle);
        model.addAttribute("sysStatColor", sysStatColor);
        model.addAttribute("sysStatRgba", sysStatRgba);

        return "dashboard";
    }

    @PostMapping("/api/verify-pin")
    @ResponseBody
    public String verifyPin(@RequestParam("pin") String pin, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            String dbPass = user.getPassword() != null ? user.getPassword().trim() : "";
            String inputPin = pin != null ? pin.trim() : "";
            if (dbPass.equals(inputPin)) return "SUCCESS";
        }
        return "DENIED";
    }

    @GetMapping("/api/files/{id}")
    @ResponseBody
    public ResponseEntity<Resource> serveFileById(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) return ResponseEntity.status(403).build();

        Optional<Document> docOpt = docRepo.findById(id);
        if (docOpt.isPresent() && docOpt.get().getUser().getId().equals(user.getId())) {
        	String filename = docOpt.get().getFileName();
            try {
                String currentDir = System.getProperty("user.dir");
                List<Path> possiblePaths = Arrays.asList( Paths.get(currentDir, "uploads", filename).normalize(), Paths.get(currentDir, "uploads", "vault", filename).normalize(), Paths.get(currentDir, "src", "main", "resources", "static", "uploads", filename).normalize(), Paths.get(currentDir, "src", "main", "resources", "static", "uploads", "vault", filename).normalize() );
                for (Path path : possiblePaths) {
                    if (Files.exists(path) && Files.isReadable(path)) {
                        Resource resource = new UrlResource(path.toUri()); String contentType = Files.probeContentType(path); String lowerName = filename.toLowerCase();
                        if (contentType == null) { if (lowerName.endsWith(".png")) contentType = "image/png"; else if (lowerName.matches(".*\\.(jpg|jpeg)$")) contentType = "image/jpeg"; else if (lowerName.endsWith(".pdf")) contentType = "application/pdf"; else if (lowerName.endsWith(".txt") || lowerName.endsWith(".csv") || lowerName.endsWith(".py") || lowerName.endsWith(".java") || lowerName.endsWith(".html")) contentType = "text/plain"; else if (lowerName.endsWith(".json") || lowerName.endsWith(".ipynb")) contentType = "application/json"; else contentType = "application/octet-stream"; }
                        String disposition = "inline"; if (contentType.equals("application/octet-stream")) { disposition = "attachment; filename=\"" + filename + "\""; }
                        return ResponseEntity.ok().header(HttpHeaders.CONTENT_TYPE, contentType).header(HttpHeaders.CONTENT_DISPOSITION, disposition).header(HttpHeaders.CACHE_CONTROL, "no-store, no-cache, must-revalidate").body(resource);
                    }
                }
            } catch (Exception e) { System.out.println("Error streaming: " + e.getMessage()); }
        }
        return ResponseEntity.notFound().build();
    }

    public String digitalPage(String folder,
                              String sortBy,
                              String redirectParam,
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

        // Determine destination module
        String targetModule = "FILES";
        String targetModuleName = "Digital Vault";
        if (redirect != null && !redirect.isBlank()) {
            if (redirect.contains("/identity")) {
                targetModule = "IDENTITY";
                targetModuleName = "Identity Matrix";
            } else if (redirect.contains("/secrets")) {
                targetModule = "SECRETS";
                targetModuleName = "Credential Locker";
            } else if (redirect.contains("/subs")) {
                targetModule = "SUBS";
                targetModuleName = "Subscriptions";
            } else if (redirect.contains("/assets")) {
                targetModule = "ASSETS";
                targetModuleName = "Physical Assets";
            } else if (redirect.contains("/pocket-lawyer")) {
                targetModule = "LAWYER";
                targetModuleName = "Pocket Lawyer AI";
            }
        }
        model.addAttribute("targetModuleName", targetModuleName);

        boolean isVaultUnlocked = Boolean.TRUE.equals(session.getAttribute("vaultUnlocked"))
                || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"));

        if (isVaultUnlocked) {
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
        }

        boolean isVaultLocked = !isVaultUnlocked;
        model.addAttribute("isVaultLocked", isVaultLocked);

        if (isVaultLocked) {
            return "digital";
        }

        // If target was another protected sub-module and is already authorized for that module, forward directly
        if (!"FILES".equals(targetModule) && redirect != null && !redirect.isBlank() && !redirect.contains("/digital") && !redirect.contains("/digital-vault")) {
            return "redirect:" + redirect;
        }

        Boolean isFake = (Boolean) session.getAttribute("isFakeVault");
        if (isFake != null && isFake) {
            model.addAttribute("documents", Collections.emptyList());
            model.addAttribute("storageDisplay", "0.00 MB");
            model.addAttribute("percentUsed", 0.0);
            return "digital";
        }
        User dbUser = userRepo.findById(user.getId()).orElse(user);
        boolean isPaidCommander = dbUser.isPaidCommander();
        model.addAttribute("isPaidCommander", isPaidCommander);

        if (!isPaidCommander && ("BILL".equalsIgnoreCase(folder) || "PROJECT".equalsIgnoreCase(folder))) {
            return "redirect:/digital?error=subscription_required&feature=" + folder.toLowerCase();
        }

        if (!isPaidCommander) {
            List<Document> invalidBills = docRepo.findByUserIdAndCategory(user.getId(), "BILL");
            if (invalidBills != null && !invalidBills.isEmpty()) {
                docRepo.deleteAll(invalidBills);
            }
            List<Document> invalidProjects = docRepo.findByUserIdAndCategory(user.getId(), "PROJECT");
            if (invalidProjects != null && !invalidProjects.isEmpty()) {
                docRepo.deleteAll(invalidProjects);
            }
        }

        Long totalSizeBytes = docRepo.getTotalStorageUsed(user.getId());
        if (totalSizeBytes == null) totalSizeBytes = 0L;
        String storageDisplay = String.format("%.2f MB", totalSizeBytes / (1024.0 * 1024.0));
        model.addAttribute("storageDisplay", storageDisplay);
        model.addAttribute("percentUsed", (totalSizeBytes / (1024.0 * 1024.0 * 1024.0) / 10.0) * 100);
        List<Document> docs = (folder!=null && !folder.isEmpty()) ? docRepo.findByUserIdAndCategory(user.getId(), folder) : docRepo.findByUserId(user.getId());
        if (!isPaidCommander) {
            docs = docs.stream().filter(d -> !"BILL".equalsIgnoreCase(d.getCategory()) && !"PROJECT".equalsIgnoreCase(d.getCategory())).collect(Collectors.toList());
        }
        if ("name".equals(sortBy)) docs.sort(Comparator.comparing(Document::getFileName));
        else docs.sort(Comparator.comparing(Document::getUploadTime).reversed());
        model.addAttribute("documents", docs);
        model.addAttribute("currentFolder", folder);
        if ("BILL".equals(folder)) {
            Map<String, Double> monthlySpend = new LinkedHashMap<>();
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MMM");
            for (int i = 5; i >= 0; i--) {
                monthlySpend.put(LocalDate.now().minusMonths(i).format(formatter), 0.0);
            }
            for (Document doc : docs) {
                if (doc.getDueDate() != null) {
                    String monthKey = doc.getDueDate().format(formatter);
                    if (monthlySpend.containsKey(monthKey)) {
                        monthlySpend.put(monthKey, monthlySpend.get(monthKey) + doc.getAmount());
                    }
                }
            }
            model.addAttribute("chartLabels", monthlySpend.keySet());
            model.addAttribute("chartData", monthlySpend.values());
        }
        return "digital";
    }

    @GetMapping({"/file-logs", "/api/audit/logs", "/api/audit/file-logs"})
    @ResponseBody
    public ResponseEntity<?> getFileLogs(@RequestParam String fileName, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return ResponseEntity.status(401).body(Collections.singletonMap("error", "Unauthorized"));
        }
        if (!featureAccessService.hasProAccess(user)) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("error", "UPGRADE_REQUIRED");
            err.put("message", "Advanced Audit Logs require Pro Commander tier.");
            err.put("requiredTier", "PRO_COMMANDER");
            return ResponseEntity.status(403).body(err);
        }
        List<Map<String, String>> logs = logRepo.findAll().stream()
                .filter(l -> l.getUser().getId().equals(user.getId()) && l.getEvent().contains(fileName))
                .sorted(Comparator.comparing(SecurityLog::getTimestamp).reversed())
                .map(l -> {
                    Map<String, String> map = new HashMap<>();
                    map.put("event", l.getEvent());
                    map.put("type", l.getLogType());
                    map.put("time", l.getTimestamp().format(DateTimeFormatter.ofPattern("dd MMM HH:mm")));
                    return map;
                }).collect(Collectors.toList());
        return ResponseEntity.ok(logs);
    }

    /**
     * Dedicated REST API endpoint for Automated Bill Scanning.
     * Enforces Subscription-Based Access Control (COMMANDER tier or active 7-day trial).
     */
    @PostMapping({"/api/scanner", "/api/scanner/bill", "/api/scanner/scan", "/api/scan/bill"})
    @ResponseBody
    public ResponseEntity<?> scanBillEndpoint(
            @RequestParam("file") MultipartFile file,
            HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return ResponseEntity.status(401).body(Collections.singletonMap("error", "Unauthorized"));
        }
        User dbUser = userRepo.findById(user.getId()).orElse(user);
        if (!featureAccessService.hasCommanderAccess(dbUser)) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("error", "UPGRADE_REQUIRED");
            err.put("message", "Automated Bill Scanning requires Commander or Pro Commander tier.");
            err.put("requiredTier", "COMMANDER");
            return ResponseEntity.status(403).body(err);
        }

        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error", "No file uploaded for scanning"));
        }

        try {
            Double extractedAmount = ocrService.extractAmountFromImage(file);
            Map<String, Object> result = new LinkedHashMap<>();
            result.put("status", "success");
            result.put("extractedAmount", extractedAmount != null ? extractedAmount : 0.0);
            result.put("fileName", file.getOriginalFilename());
            return ResponseEntity.ok(result);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "OCR extraction failed: " + e.getMessage()));
        }
    }

    @PostMapping("/uploadDocument")
    public String ud(@RequestParam(value = "file", required = false) MultipartFile file,
                     @RequestParam("category") String category,
                     @RequestParam(required=false) Double amount,
                     @RequestParam(required=false) String dueDate,
                     @RequestParam(required=false) String billName,
                     HttpSession s) {

        User u = (User) s.getAttribute("loggedInUser");
        if (u != null) {
            // Keep vault session unlocked during file upload
            s.setAttribute("vaultUnlocked", true);
            s.setAttribute("vault_unlocked", true);
            s.setAttribute("active_vault_module", "FILES");

            User dbUser = userRepo.findById(u.getId()).orElse(u);
            boolean isPaidCommander = dbUser.isPaidCommander();
            if (!featureAccessService.hasCommanderAccess(dbUser) && "BILL".equalsIgnoreCase(category)) {
                return "redirect:/subscription?error=upgrade_required&feature=scanner";
            }
            if (!featureAccessService.hasCommanderAccess(dbUser) && "PROJECT".equalsIgnoreCase(category)) {
                return "redirect:/subscription?error=upgrade_required&feature=project";
            }
            if (!isPaidCommander && ("BILL".equalsIgnoreCase(category) || "PROJECT".equalsIgnoreCase(category))) {
                return "redirect:/digital-vault-dashboard?error=subscription_required&feature=" + category.toLowerCase();
            }

            if ("BILL".equals(category)) {
                Double finalAmount = (amount != null) ? amount : 0.0;

                if (file != null && !file.isEmpty() && finalAmount == 0.0) {
                    if (!featureAccessService.hasCommanderAccess(dbUser)) {
                        return "redirect:/subscription?error=upgrade_required&feature=scanner";
                    }
                    System.out.println("[SYSTEM] No amount provided. Routing file to Smart OCR Engine...");
                    finalAmount = ocrService.extractAmountFromImage(file);
                }

                String cleanName = (billName != null && !billName.trim().isEmpty()) ? billName :
                                   (file != null && !file.isEmpty() ? StringUtils.cleanPath(file.getOriginalFilename()) : "Unnamed Bill");
                cleanName = Paths.get(cleanName).getFileName().toString().replaceAll("[/\\\\]", "");
                if (cleanName.isBlank()) cleanName = "bill_" + System.currentTimeMillis() + ".pdf";

                String lowerClean = cleanName.toLowerCase();
                if (lowerClean.endsWith(".exe") || lowerClean.endsWith(".bat") || lowerClean.endsWith(".cmd") ||
                    lowerClean.endsWith(".sh") || lowerClean.endsWith(".php") || lowerClean.endsWith(".jsp") ||
                    lowerClean.endsWith(".jar") || lowerClean.endsWith(".vbs") || lowerClean.endsWith(".ps1")) {
                    return "redirect:/digital?error=unsafe_file_type";
                }

                String finalName = UUID.randomUUID().toString().substring(0, 8) + "_" + cleanName;

                if (file != null && !file.isEmpty()) {
                    try {
                        String currentDir = System.getProperty("user.dir");
                        Path uploadPath = Paths.get(currentDir, "uploads");
                        if (!Files.exists(uploadPath)) Files.createDirectories(uploadPath);
                        Path dest = uploadPath.resolve(finalName).normalize();
                        if (dest.toAbsolutePath().normalize().startsWith(uploadPath.toAbsolutePath().normalize())) {
                            Files.copy(file.getInputStream(), dest, StandardCopyOption.REPLACE_EXISTING);
                        }
                    } catch (Exception e) {
                        System.out.println("[ERROR] Failed to save physical bill image: " + e.getMessage());
                    }
                }

                Document doc = new Document();
                doc.setFileName(finalName);
                doc.setCategory("BILL");
                doc.setAmount(finalAmount);
                if (dueDate != null && !dueDate.isEmpty()) doc.setDueDate(LocalDate.parse(dueDate));
                doc.setUploadTime(LocalDateTime.now());
                doc.setStatus("UNPAID");
                doc.setFileSize(file != null ? file.getSize() : 0L);
                doc.setFileType(file != null ? file.getContentType() : "virtual/bill");
                doc.setUser(u);
                docRepo.save(doc);

            } else if (file != null && !file.isEmpty()) {
                docService.store(file, category, amount, dueDate, u);
            } else {
                Document doc = new Document();
                doc.setFileName(billName != null && !billName.trim().isEmpty() ? billName : "General Asset");
                doc.setCategory(category);
                doc.setUploadTime(LocalDateTime.now());
                doc.setFileSize(0L);
                doc.setUser(u);
                docRepo.save(doc);
            }
        }
        return "redirect:/digital-vault-dashboard";
    }

    @PostMapping("/deleteDoc/{id}") public String dd(@PathVariable Long id, HttpSession s) { User u = (User) s.getAttribute("loggedInUser"); if(u!=null) { s.setAttribute("vaultUnlocked", true); s.setAttribute("vault_unlocked", true); s.setAttribute("active_vault_module", "FILES"); docService.delete(id, u); } return "redirect:/digital-vault-dashboard"; }
    @GetMapping("/deleteDoc/{id}") public String deleteDocSafeRedirect() { return "redirect:/digital-vault-dashboard"; }
    @PostMapping("/renameDoc") public String renameDoc(@RequestParam("id") Long id, @RequestParam("newName") String newName, HttpSession s) { User u = (User) s.getAttribute("loggedInUser"); if(u!=null) { s.setAttribute("vaultUnlocked", true); s.setAttribute("vault_unlocked", true); s.setAttribute("active_vault_module", "FILES"); docService.rename(id, newName, u); } return "redirect:/digital-vault-dashboard"; }
    @GetMapping("/exportBills") public void exportBills(HttpServletResponse response, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            User dbUser = userRepo.findById(user.getId()).orElse(user);
            if (!dbUser.isPaidCommander()) {
                try {
                    response.sendRedirect("/digital?error=subscription_required&feature=bill");
                } catch (Exception ignored) {}
                return;
            }
            try {
                List<Document> bills = docRepo.findByUserIdAndCategory(user.getId(), "BILL");
                response.setContentType("text/csv");
                response.setHeader("Content-Disposition", "attachment; filename=\"My_Bills.csv\"");
                PrintWriter writer = response.getWriter();
                writer.println("Bill Name,Amount,Status,Due Date");
                for (Document bill : bills) {
                    writer.printf("%s,%s,%s,%s%n", bill.getFileName(), bill.getAmount(), bill.getStatus(), bill.getDueDate());
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
    @GetMapping("/digital/identity")
    public String identityPage(HttpSession session, Model model) {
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
        String activeModule = (String) session.getAttribute("active_vault_module");
        boolean isUnlocked = (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked")))
                && (activeModule == null || "IDENTITY".equals(activeModule));
        if (!isUnlocked) return "redirect:/digital-vault?redirect=/digital/identity";
        Boolean isFake = (Boolean) session.getAttribute("isFakeVault");
        if (isFake != null && isFake) {
            model.addAttribute("cards", Collections.emptyList());
            model.addAttribute("cardCount", 0);
            model.addAttribute("isPaidCommander", false);
            model.addAttribute("limitReached", false);
            return "identity";
        }
        User dbUser = userRepo.findById(user.getId()).orElse(user);
        boolean isPaidCommander = dbUser.getSubscriptionTier() != null && dbUser.getSubscriptionTier().meetsRequirement(SubscriptionTier.COMMANDER);
        List<IdentityCard> cards = cardRepo.findByUserId(dbUser.getId());
        int cardCount = cards.size();
        boolean limitReached = !isPaidCommander && cardCount >= 2;
        model.addAttribute("cards", cards);
        model.addAttribute("cardCount", cardCount);
        model.addAttribute("isPaidCommander", isPaidCommander);
        model.addAttribute("limitReached", limitReached);
        return "identity";
    }

    @PostMapping("/addCard")
    public String addCard(@RequestParam String cardName, @RequestParam String cardHolder, @RequestParam String cardNumber, @RequestParam String expiryDate, @RequestParam String colorTheme, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            User dbUser = userRepo.findById(user.getId()).orElse(user);
            boolean isPaidCommander = dbUser.getSubscriptionTier() != null && dbUser.getSubscriptionTier().meetsRequirement(SubscriptionTier.COMMANDER);
            long cardCount = cardRepo.findByUserId(dbUser.getId()).size();
            if (!isPaidCommander && cardCount >= 2) {
                return "redirect:/digital/identity?error=limit_reached";
            }
            IdentityCard card = new IdentityCard();
            card.setCardName(cardName);
            card.setCardHolder(cardHolder);
            card.setCardNumber(cardNumber);
            card.setExpiryDate(expiryDate);
            card.setColorTheme(colorTheme);
            card.setUser(dbUser);
            cardRepo.save(card);
        }
        return "redirect:/digital/identity";
    }

    @PostMapping("/deleteCard/{id}")
    public String deleteCard(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            cardRepo.findById(id).ifPresent(card -> {
                if (card.getUser() != null && card.getUser().getId().equals(user.getId())) {
                    cardRepo.delete(card);
                }
            });
        }
        return "redirect:/digital/identity?deleted=true";
    }

    @GetMapping("/deleteCard/{id}")
    public String deleteCardSafeRedirect() {
        return "redirect:/digital/identity";
    }

    @GetMapping("/digital/secrets")
    public String secretsPage(HttpSession session, Model model) {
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
        String activeModule = (String) session.getAttribute("active_vault_module");
        boolean isUnlocked = (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked")))
                && (activeModule == null || "SECRETS".equals(activeModule));
        if (!isUnlocked) return "redirect:/digital-vault?redirect=/digital/secrets";
        Boolean isFake = (Boolean) session.getAttribute("isFakeVault");
        if (isFake != null && isFake) {
            model.addAttribute("secrets", Collections.emptyList());
            model.addAttribute("secretCount", 0);
            model.addAttribute("isPaidCommander", false);
            model.addAttribute("limitReached", false);
            return "secrets";
        }
        User dbUser = userRepo.findById(user.getId()).orElse(user);
        boolean isPaidCommander = dbUser.getSubscriptionTier() != null && dbUser.getSubscriptionTier().meetsRequirement(SubscriptionTier.COMMANDER);
        List<Credential> secrets = credRepo.findByUserId(dbUser.getId());
        int secretCount = secrets.size();
        boolean limitReached = !isPaidCommander && secretCount >= 5;
        model.addAttribute("secrets", secrets);
        model.addAttribute("secretCount", secretCount);
        model.addAttribute("isPaidCommander", isPaidCommander);
        model.addAttribute("limitReached", limitReached);
        return "secrets";
    }

    @PostMapping("/addSecret")
    public String addSecret(@RequestParam String title, @RequestParam(required=false) String username, @RequestParam String secretValue, @RequestParam String category, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            User dbUser = userRepo.findById(user.getId()).orElse(user);
            boolean isPaidCommander = dbUser.getSubscriptionTier() != null && dbUser.getSubscriptionTier().meetsRequirement(SubscriptionTier.COMMANDER);
            long secretCount = credRepo.findByUserId(dbUser.getId()).size();
            if (!isPaidCommander && secretCount >= 5) {
                return "redirect:/digital/secrets?error=limit_reached";
            }
            Credential c = new Credential();
            c.setTitle(title);
            c.setUsername(username);
            c.setSecretValue(secretValue);
            c.setCategory(category);
            c.setUser(dbUser);
            credRepo.save(c);
        }
        return "redirect:/digital/secrets";
    }

    @PostMapping("/deleteSecret/{id}")
    public String deleteSecret(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            credRepo.findById(id).ifPresent(c -> {
                if (c.getUser() != null && c.getUser().getId().equals(user.getId())) {
                    credRepo.delete(c);
                }
            });
        }
        return "redirect:/digital/secrets";
    }

    @GetMapping("/deleteSecret/{id}")
    public String deleteSecretSafeRedirect() {
        return "redirect:/digital/secrets";
    }

    @GetMapping("/digital/subs")
    public String subsPage(HttpSession session, Model model) {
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
        boolean isUnlocked = Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"));
        if (!isUnlocked) return "redirect:/digital-vault?redirect=/digital/subs";
        Boolean isFake = (Boolean) session.getAttribute("isFakeVault");
        if (isFake != null && isFake) {
            model.addAttribute("subscriptions", Collections.emptyList());
            model.addAttribute("totalMonthly", 0.0);
            return "subs";
        }
        List<Subscription> subs = subRepo.findByUserId(user.getId());
        double totalMonthly = financialService.selectMonthlySubscriptionBurn(subs);
        model.addAttribute("subscriptions", subs);
        model.addAttribute("totalMonthly", totalMonthly);
        return "subs";
    }

    @PostMapping("/addSub")
    public String addSub(@RequestParam String serviceName, @RequestParam Double cost, @RequestParam String nextBillingDate, @RequestParam String cycle, @RequestParam String icon, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            Subscription s = new Subscription();
            s.setServiceName(serviceName);
            s.setCost(cost);
            s.setNextBillingDate(LocalDate.parse(nextBillingDate));
            s.setCycle(cycle);
            s.setIcon(icon);
            s.setUser(user);
            subRepo.save(s);
        }
        return "redirect:/digital/subs";
    }

    @PostMapping("/deleteSub/{id}")
    public String deleteSub(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            subRepo.findById(id).ifPresent(s -> {
                if (s.getUser() != null && s.getUser().getId().equals(user.getId())) {
                    subRepo.delete(s);
                }
            });
        }
        return "redirect:/digital/subs";
    }

    @GetMapping("/deleteSub/{id}")
    public String deleteSubSafeRedirect() {
        return "redirect:/digital/subs";
    }

    @GetMapping("/digital/assets")
    public String assetsPage(HttpSession session, Model model) {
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
        boolean isUnlocked = Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"));
        if (!isUnlocked) return "redirect:/digital-vault?redirect=/digital/assets";
        Boolean isFake = (Boolean) session.getAttribute("isFakeVault");
        if (isFake != null && isFake) {
            model.addAttribute("assets", Collections.emptyList());
            model.addAttribute("totalValue", 0.0);
            return "assets";
        }
        List<PhysicalAsset> assets = assetRepo.findByUserId(user.getId());
        double totalValue = financialService.selectTotalAssetValue(assets);
        model.addAttribute("assets", assets);
        model.addAttribute("totalValue", totalValue);
        return "assets";
    }

    @PostMapping("/addAsset")
    public String addAsset(@RequestParam String name, @RequestParam String category, @RequestParam String serialNumber, @RequestParam Double purchasePrice, @RequestParam String purchaseDate, @RequestParam String warrantyExpiry, @RequestParam String icon, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            PhysicalAsset asset = new PhysicalAsset();
            asset.setName(name);
            asset.setCategory(category);
            asset.setSerialNumber(serialNumber);
            asset.setPurchasePrice(purchasePrice);
            asset.setPurchaseDate(LocalDate.parse(purchaseDate));
            asset.setWarrantyExpiry(LocalDate.parse(warrantyExpiry));
            asset.setIcon(icon);
            asset.setUser(user);
            assetRepo.save(asset);
        }
        return "redirect:/digital/assets";
    }

    @PostMapping("/deleteAsset/{id}")
    public String deleteAsset(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user != null) {
            assetRepo.findById(id).ifPresent(a -> {
                if (a.getUser() != null && a.getUser().getId().equals(user.getId())) {
                    assetRepo.delete(a);
                }
            });
        }
        return "redirect:/digital/assets";
    }

    @GetMapping("/deleteAsset/{id}")
    public String deleteAssetSafeRedirect() {
        return "redirect:/digital/assets";
    }

    @PostMapping("/updateProfile")
    public String updateProfile(
            @RequestParam("firstName") String firstName,
            @RequestParam("lastName") String lastName,
            @RequestParam(value = "jobTitle", required = false) String jobTitle,
            @RequestParam(value = "email", required = false) String email,
            @RequestParam(value = "phoneNumber", required = false) String phoneNumber,
            @RequestParam(value = "newPassword", required = false) String newPassword,
            @RequestParam(value = "adminPassword", required = false) String adminPassword,
            @RequestParam(value = "telemetrySeed", required = false) String telemetrySeed,
            @RequestParam(value = "profileImage", required = false) MultipartFile profileImage,
            @RequestParam(value = "redirect", required = false) String redirect,
            HttpSession session) {

        User currentUser = (User) session.getAttribute("loggedInUser");
        if (currentUser == null) return "redirect:/";

        User dbUser = userRepo.findById(currentUser.getId()).orElse(currentUser);

        dbUser.setFirstName(firstName);
        dbUser.setLastName(lastName);
        if (jobTitle != null) {
            dbUser.setJobTitle(jobTitle);
        }

        if (email != null && !email.trim().isEmpty()) {
            String cleanEmail = email.trim().toLowerCase();
            if (!cleanEmail.equalsIgnoreCase(dbUser.getEmail())) {
                User existing = userRepo.findByEmail(cleanEmail);
                if (existing == null || existing.getId().equals(dbUser.getId())) {
                    dbUser.setEmail(cleanEmail);
                }
            }
        }

        if (phoneNumber != null) {
            dbUser.setPhoneNumber(phoneNumber.trim());
        }

        if (newPassword != null && !newPassword.trim().isEmpty()) {
            String rawNewPassword = newPassword.trim();
            if (!PasswordSecurityUtil.isStrongOrUltraStrong(rawNewPassword)) {
                String target = (redirect != null && !redirect.isBlank() && redirect.startsWith("/")) ? redirect : "/dashboard";
                return "redirect:" + target + (target.contains("?") ? "&" : "?") + "error=weak_password";
            }
            dbUser.setPassword(passwordEncoder.encode(rawNewPassword));
            dbUser.setVaultPassword(rawNewPassword);
        }
        if (adminPassword != null && !adminPassword.trim().isEmpty() && "ROLE_ADMIN".equals(dbUser.getRole())) {
            String rawAdminPassword = adminPassword.trim();
            if (!PasswordSecurityUtil.isStrongOrUltraStrong(rawAdminPassword)) {
                String target = (redirect != null && !redirect.isBlank() && redirect.startsWith("/")) ? redirect : "/dashboard";
                return "redirect:" + target + (target.contains("?") ? "&" : "?") + "error=weak_password";
            }
            dbUser.setAdminPassword(passwordEncoder.encode(rawAdminPassword));
        }
        if (telemetrySeed != null && !telemetrySeed.trim().isEmpty()) {
            dbUser.setCustomDuressKeyHash(passwordEncoder.encode(telemetrySeed.trim()));
        }

        if (profileImage != null && !profileImage.isEmpty()) {
            try {
                String fileName = StringUtils.cleanPath(profileImage.getOriginalFilename());
                String ext = getFileExtension(fileName).toLowerCase();
                String contentType = profileImage.getContentType();
                // Security Hardening: Block SVG, GIF and other scripts/active content to prevent stored XSS attacks
                if (List.of("jpg", "jpeg", "png", "webp").contains(ext) &&
                        contentType != null &&
                        (contentType.equalsIgnoreCase("image/jpeg") || contentType.equalsIgnoreCase("image/png") || contentType.equalsIgnoreCase("image/webp"))) {
                    String uniqueFileName = "profile_" + dbUser.getId() + "_" + System.currentTimeMillis() + "." + ext;
                    String uploadDir = "uploads/profiles/"; Path uploadPath = Paths.get(uploadDir);
                    if (!Files.exists(uploadPath)) Files.createDirectories(uploadPath);
                    try (var inputStream = profileImage.getInputStream()) {
                        Path filePath = uploadPath.resolve(uniqueFileName).normalize();
                        if (filePath.toAbsolutePath().normalize().startsWith(uploadPath.toAbsolutePath().normalize())) {
                            Files.copy(inputStream, filePath, StandardCopyOption.REPLACE_EXISTING);
                            dbUser.setProfileImagePath("profiles/" + uniqueFileName);
                        }
                    }
                }
            } catch (Exception e) { e.printStackTrace(); }
        }

        User savedUser = userRepo.save(dbUser);
        session.setAttribute("loggedInUser", savedUser);

        // Preserve unlocked vault state across profile updates
        Boolean wasVaultUnlocked = Boolean.TRUE.equals(session.getAttribute("vaultUnlocked"))
                || Boolean.TRUE.equals(session.getAttribute("vault_unlocked"));
        if (wasVaultUnlocked) {
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("active_vault_module", "FILES");
            if (redirect != null && (redirect.equals("/digital-vault") || redirect.equals("/digital") || redirect.startsWith("/digital?"))) {
                return "redirect:/digital-vault-dashboard";
            }
        }

        if (redirect != null && !redirect.isBlank() && redirect.startsWith("/")) {
            return "redirect:" + redirect;
        }
        return "redirect:/dashboard";
    }

    @PostMapping("/api/user/telemetry-seed")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> updateTelemetrySeed(
            @RequestParam(value = "telemetrySeed", required = false) String formSeed,
            @RequestBody(required = false) Map<String, String> body,
            HttpSession session,
            org.springframework.security.core.Authentication authentication) {

        User sessionUser = (User) session.getAttribute("loggedInUser");
        if (sessionUser == null && authentication != null && authentication.isAuthenticated()) {
            String email = authentication.getName();
            if (email != null) sessionUser = userRepo.findByEmail(email);
        }
        if (sessionUser == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "Unauthorized"));
        }

        User dbUser = userRepo.findById(sessionUser.getId()).orElse(sessionUser);

        String seed = formSeed;
        if ((seed == null || seed.isBlank()) && body != null) {
            seed = body.get("telemetrySeed");
            if (seed == null) seed = body.get("seed");
        }

        if (seed != null && !seed.trim().isEmpty()) {
            dbUser.setCustomDuressKeyHash(passwordEncoder.encode(seed.trim()));
        } else {
            dbUser.setCustomDuressKeyHash(null);
        }

        User savedUser = userRepo.save(dbUser);
        session.setAttribute("loggedInUser", savedUser);

        return ResponseEntity.ok(Map.of("success", true, "message", "Telemetry seed synchronized"));
    }

    @PostMapping("/api/user/phone")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> updatePhoneApi(
            @RequestParam(value = "phoneNumber", required = false) String formPhone,
            @RequestBody(required = false) Map<String, String> body,
            HttpSession session,
            org.springframework.security.core.Authentication authentication) {

        User sessionUser = (User) session.getAttribute("loggedInUser");
        if (sessionUser == null && authentication != null && authentication.isAuthenticated()) {
            String email = authentication.getName();
            if (email != null) sessionUser = userRepo.findByEmail(email);
        }
        if (sessionUser == null) {
            return ResponseEntity.status(401).body(Map.of("success", false, "message", "Unauthorized"));
        }

        String phone = formPhone;
        if ((phone == null || phone.isBlank()) && body != null) {
            phone = body.get("phoneNumber");
            if (phone == null) phone = body.get("phone");
        }

        if (phone == null || phone.trim().replaceAll("[^0-9]", "").length() < 8) {
            return ResponseEntity.badRequest().body(Map.of("success", false, "message", "Please enter a valid mobile phone number."));
        }

        User dbUser = userRepo.findById(sessionUser.getId()).orElse(sessionUser);
        dbUser.setPhoneNumber(phone.trim());
        User savedUser = userRepo.save(dbUser);
        session.setAttribute("loggedInUser", savedUser);

        return ResponseEntity.ok(Map.of("success", true, "phoneNumber", savedUser.getPhoneNumber()));
    }

    @PostMapping("/deleteAccount")
    public String deleteAccount(HttpSession session) {
        User currentUser = (User) session.getAttribute("loggedInUser");
        if (currentUser != null && !"ROLE_ADMIN".equals(currentUser.getRole())) {
            User dbUser = userRepo.findById(currentUser.getId()).orElse(null);
            if (dbUser != null) {
                dbUser.setActive(false);
                userRepo.save(dbUser);
            }
            session.invalidate();
            return "redirect:/?logout=true";
        }
        return "redirect:/dashboard";
    }

    private String getFileExtension(String fileName) { if (fileName == null || fileName.lastIndexOf('.') == -1) return "jpg"; return fileName.substring(fileName.lastIndexOf('.') + 1); }
    @GetMapping("/api/live-stream") @ResponseBody public List<Map<String, String>> getLiveStream(HttpSession session) { User user = (User) session.getAttribute("loggedInUser"); if (user == null) return Collections.emptyList(); List<Map<String, String>> stream = new ArrayList<>(); DateTimeFormatter timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss"); String now = LocalDateTime.now().format(timeFmt); long pending = docRepo.countPendingBills(user.getId()); stream.add(createLogEntry(now, "Radar Check: " + pending + " pending bills detected.", pending > 0 ? "log-warn" : "log-normal")); stream.add(createLogEntry(now, "Asset Register: " + assetRepo.findByUserId(user.getId()).size() + " physical assets secured.", "log-sys")); stream.add(createLogEntry(now, "Credential Locker: " + credRepo.findByUserId(user.getId()).size() + " active encrypted keys.", "log-normal")); stream.add(createLogEntry(now, "Identity Matrix: " + cardRepo.findByUserId(user.getId()).size() + " identity cards synced.", "log-normal")); List<SecurityLog> dbLogs = logRepo.findAll().stream().filter(l -> l.getUser().getId().equals(user.getId())).sorted(Comparator.comparing(SecurityLog::getTimestamp).reversed()).limit(5).collect(Collectors.toList()); for(SecurityLog log : dbLogs) { String css = "log-normal"; if (log.getLogType() != null) { if (log.getLogType().toUpperCase().contains("WARN")) css = "log-warn"; if (log.getLogType().toUpperCase().contains("DELETE") || log.getLogType().toUpperCase().contains("CRIT")) css = "log-crit"; } stream.add(createLogEntry(log.getTimestamp().format(timeFmt), log.getEvent(), css)); } return stream; }
    private Map<String, String> createLogEntry(String time, String text, String type) { Map<String, String> m = new HashMap<>(); m.put("time", time); m.put("text", text); m.put("type", type); return m; }
    @PostMapping("/api/addNote") @ResponseBody public String addNote(@RequestParam("content") String content, HttpSession session) { User user = (User) session.getAttribute("loggedInUser"); if (user != null && content != null && !content.trim().isEmpty()) { Note note = new Note(); note.setContent(content); note.setUser(user); noteRepo.save(note); return "SUCCESS"; } return "ERROR"; }
    @GetMapping("/api/notes") @ResponseBody public List<Map<String, String>> getNotes(HttpSession session) { User user = (User) session.getAttribute("loggedInUser"); if (user == null) return Collections.emptyList(); return noteRepo.findByUserIdOrderByTimestampDesc(user.getId()).stream().map(n -> { Map<String, String> m = new HashMap<>(); m.put("id", n.getId().toString()); m.put("content", n.getContent()); m.put("time", n.getTimestamp().format(DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm"))); return m; }).collect(Collectors.toList()); }
    @PostMapping("/api/deleteNote") @ResponseBody public String deleteNote(@RequestParam("id") Long id, HttpSession session) { User user = (User) session.getAttribute("loggedInUser"); if (user != null) { noteRepo.findById(id).ifPresent(n -> { if (n.getUser() != null && n.getUser().getId().equals(user.getId())) noteRepo.delete(n); }); } return "DELETED"; }
    @GetMapping("/career") public String careerPage(HttpSession session, Model model) { User user = (User) session.getAttribute("loggedInUser"); if (user == null) return "redirect:/"; session.removeAttribute("vaultUnlocked"); session.removeAttribute("vault_unlocked"); session.removeAttribute("active_vault_module"); session.removeAttribute("isFakeVault"); return "career"; }
    @GetMapping("/wellness") public String wellnessPage(HttpSession session, Model model) { User user = (User) session.getAttribute("loggedInUser"); if (user == null) return "redirect:/"; session.removeAttribute("vaultUnlocked"); session.removeAttribute("vault_unlocked"); session.removeAttribute("active_vault_module"); session.removeAttribute("isFakeVault"); return "wellness"; }
    @GetMapping("/wellness/sanctuary") public String sanctuaryPage(HttpSession session, Model model) { User user = (User) session.getAttribute("loggedInUser"); if (user == null) return "redirect:/"; return "sanctuary"; }
    @GetMapping("/wellness/forge") public String forgePage(HttpSession session, Model model) { User user = (User) session.getAttribute("loggedInUser"); if (user == null) return "redirect:/"; return "forge"; }
    @GetMapping("/wellness/vision") public String visionPage(HttpSession session, Model model) { User user = (User) session.getAttribute("loggedInUser"); if (user == null) return "redirect:/"; return "vision"; }
    @GetMapping("/wellness/physical") public String physicalPage(HttpSession session, Model model) { User user = (User) session.getAttribute("loggedInUser"); if (user == null) return "redirect:/"; return "physical"; }
    @GetMapping("/access-denied") public String accessDenied() { return "redirect:/dashboard?error=access-denied"; }

    @GetMapping("/api/workspaces")
    @ResponseBody
    public List<Map<String, Object>> getUserWorkspaces(HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return Collections.emptyList();
        }
        List<Map<String, Object>> isolatedWorkspaces = new ArrayList<>();
        return isolatedWorkspaces;
    }

    @PostMapping("/api/chat")
    @ResponseBody
    public Map<String, String> processChatMessage(@RequestParam("message") String message) {
        String lowerMsg = message.toLowerCase();
        String responseText = "I am Nexus, the LifeOS AI Guide. I can explain the Digital Vault, the Career Roadmap, the Mental Health Sanctuary, or system security. What would you like to know?";

        if (lowerMsg.contains("vault") || lowerMsg.contains("storage") || lowerMsg.contains("documents")) {
            responseText = "The Digital Vault is a secure, AES-256 encrypted storage system for your sensitive documents, credentials, and identity cards. You will need your secure PIN to unlock it.";
        } else if (lowerMsg.contains("focus") || lowerMsg.contains("sanctuary") || lowerMsg.contains("mental")) {
            responseText = "The Mental Health Sanctuary tracks your physiological metrics and Focus Minutes. Logging standard Pomodoro sessions automatically updates your global stats.";
        } else if (lowerMsg.contains("career") || lowerMsg.contains("roadmap")) {
            responseText = "The Career Roadmap module allows you to track trajectory planning, skill acquisition, and network management for your professional growth.";
        } else if (lowerMsg.contains("security") || lowerMsg.contains("lockdown") || lowerMsg.contains("admin")) {
            responseText = "LifeOS features military-grade security. The Overwatch Command can instantly freeze accounts or trigger a global Emergency Lockdown, severing all standard operator access.";
        } else if (lowerMsg.contains("hello") || lowerMsg.contains("hi") || lowerMsg.contains("hey")) {
            responseText = "Greetings, Operator. All LifeOS systems are currently optimal. How can I assist your navigation today?";
        } else if (lowerMsg.contains("who created") || lowerMsg.contains("who made") || lowerMsg.contains("developer")) {
            responseText = "LifeOS was architected and engineered for maximum productivity and security. and it is currently undergoing presentation review.";
        }

        Map<String, String> response = new HashMap<>();
        response.put("reply", responseText);
        return response;
    }

    // ==========================================
    // NEW PHASE 3: VAULT AI CHAT ENDPOINT
    // ==========================================
    @PostMapping("/api/vault/chat")
    @ResponseBody
    public Map<String, String> vaultChatQuery(@RequestParam("message") String message, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        Map<String, String> response = new HashMap<>();
        if (user == null) {
            response.put("reply", "Access Denied. Please authenticate.");
            return response;
        }

        String searchReply = vaultSearchService.searchVault(user.getId(), message);
        response.put("reply", searchReply);
        return response;
    }
    // ==========================================

    @GetMapping("/blackbox")
    public String showBlackBox() {
        return "blackbox";
    }

    @PostMapping("/updateFailsafe")
    public String updateFailsafe(
            @RequestParam(value = "failsafeEnabled", required = false) String failsafeEnabled,
            @RequestParam(value = "heirEmail", required = false) String heirEmail,
            @RequestParam(value = "triggerDays", required = false) Integer triggerDays,
            HttpSession session) {

        User u = (User) session.getAttribute("loggedInUser");
        if (u != null) {
            User dbUser = userRepo.findById(u.getId()).orElse(null);
            if (dbUser != null) {
                boolean isEnabled = "on".equals(failsafeEnabled);
                if (isEnabled && !dbUser.hasDeadmanAccess()) {
                    return "redirect:/dashboard?error=subscription_required";
                }
                dbUser.setFailsafeEnabled(isEnabled);

                if (isEnabled) {
                    dbUser.setHeirEmail(heirEmail);
                    dbUser.setTriggerDays(triggerDays != null ? triggerDays : 90);
                } else {
                    dbUser.setHeirEmail(null);
                    dbUser.setTriggerDays(null);
                }

                userRepo.save(dbUser);
                session.setAttribute("loggedInUser", dbUser);
            }
        }
        return "redirect:/dashboard?failsafe_updated=true";
    }

    @GetMapping("/api/test-failsafe")
    public String testFailsafe(@RequestParam("daysOffline") int daysOffline,HttpSession session) {
        User u = (User) session.getAttribute("loggedInUser");
        if (u == null) return "redirect:/";

        User dbUser = userRepo.findById(u.getId()).orElse(null);
        if (dbUser != null) {
            if (!dbUser.hasDeadmanAccess()) {
                return "redirect:/dashboard?error=subscription_required";
            }
            dbUser.setLastActiveDate(LocalDateTime.now().minusDays(daysOffline));
            userRepo.save(dbUser);
            legacyService.executeFailsafeLogic();
            return "redirect:/dashboard?override_success=true";
        }
        return "redirect:/dashboard";
    }

    // ====================================================================
    // PHASE 1: AUTONOMOUS LEGAL & CONTRACT AGENT ("POCKET LAWYER")
    // ====================================================================
    @PostMapping({"/api/legal/analyze", "/api/lawyer/analyze"})
    @ResponseBody
    public ResponseEntity<?> analyzeContractEndpoint(
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "jurisdiction", required = false) String jurisdiction,
            HttpSession session) {

        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return ResponseEntity.status(403).body(Collections.singletonMap("error", "Unauthorized"));
        }

        if (!featureAccessService.hasProAccess(user)) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("error", "UPGRADE_REQUIRED");
            err.put("message", "Pocket Lawyer AI requires Pro Commander tier.");
            err.put("requiredTier", "PRO_COMMANDER");
            return ResponseEntity.status(403).body(err);
        }

        LegalContractAgentService.ContractAnalysisResult analysis = 
                legalAgentService.analyzeContract(file, jurisdiction, user.getId());

        // Persist to user's permanent Contract Library
        try {
            LegalContract savedContract = legalContractService.saveContract(user, file, analysis, analysis.getFullAnalyzedText());
            if (savedContract != null) {
                analysis.setDocumentId(savedContract.getId().toString());
            }
        } catch (Exception e) {
            System.err.println("[MainController] Error saving persistent contract: " + e.getMessage());
        }

        // Cache active analysis in user session for conversational follow-up & letter generation
        session.setAttribute("ACTIVE_LEGAL_ANALYSIS", analysis);
        if (analysis.getDocumentId() != null) {
            session.setAttribute("ACTIVE_LEGAL_ANALYSIS_" + analysis.getDocumentId(), analysis);
        }

        return ResponseEntity.ok(analysis);
    }

    @PostMapping({"/api/legal/letter/generate", "/api/lawyer/letter/generate"})
    @ResponseBody
    public ResponseEntity<?> generateDefenseLetterEndpoint(
            @RequestBody Map<String, Object> request,
            HttpSession session) {

        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return ResponseEntity.status(403).body(Collections.singletonMap("error", "Unauthorized"));
        }

        if (!featureAccessService.hasProAccess(user)) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("error", "UPGRADE_REQUIRED");
            err.put("message", "Pocket Lawyer AI requires Pro Commander tier.");
            err.put("requiredTier", "PRO_COMMANDER");
            return ResponseEntity.status(403).body(err);
        }

        String docId = (String) request.get("documentId");
        LegalContractAgentService.ContractAnalysisResult analysis = null;
        if (docId != null) {
            analysis = (LegalContractAgentService.ContractAnalysisResult) session.getAttribute("ACTIVE_LEGAL_ANALYSIS_" + docId);
        }
        if (analysis == null) {
            analysis = (LegalContractAgentService.ContractAnalysisResult) session.getAttribute("ACTIVE_LEGAL_ANALYSIS");
        }
        if (analysis == null && docId != null) {
            try {
                Long cId = Long.parseLong(docId);
                analysis = legalContractService.getContractAnalysis(cId, user);
            } catch (Exception ignored) {}
        }

        if (analysis == null) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error", "No active contract analysis found in session. Please audit a document first."));
        }

        String letterType = (String) request.getOrDefault("letterType", "NEGOTIATION");
        String tone = (String) request.getOrDefault("tone", "BALANCED");
        String senderName = (String) request.getOrDefault("senderName", "");
        String recipientName = (String) request.getOrDefault("recipientName", "");
        String customObjective = (String) request.getOrDefault("customObjective", "");

        List<Integer> selectedIssueIndices = new ArrayList<>();
        Object indicesObj = request.get("selectedIssueIndices");
        if (indicesObj instanceof List) {
            for (Object item : (List<?>) indicesObj) {
                if (item instanceof Number) {
                    selectedIssueIndices.add(((Number) item).intValue());
                }
            }
        }

        String letter = legalAgentService.generateCustomDefenseLetter(
                analysis, letterType, tone, senderName, recipientName, customObjective, selectedIssueIndices);

        return ResponseEntity.ok(Map.of("status", "success", "letter", letter));
    }

    @PostMapping({"/api/legal/chat", "/api/lawyer/chat"})
    @ResponseBody
    public ResponseEntity<?> legalContractChatEndpoint(
            @RequestBody Map<String, Object> request,
            HttpSession session) {

        User user = (User) session.getAttribute("loggedInUser");
        if (user == null) {
            return ResponseEntity.status(403).body(Collections.singletonMap("error", "Unauthorized"));
        }

        if (!featureAccessService.hasProAccess(user)) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("error", "UPGRADE_REQUIRED");
            err.put("message", "Pocket Lawyer AI requires Pro Commander tier.");
            err.put("requiredTier", "PRO_COMMANDER");
            return ResponseEntity.status(403).body(err);
        }

        String docId = (String) request.get("documentId");
        LegalContractAgentService.ContractAnalysisResult analysis = null;
        if (docId != null) {
            analysis = (LegalContractAgentService.ContractAnalysisResult) session.getAttribute("ACTIVE_LEGAL_ANALYSIS_" + docId);
        }
        if (analysis == null) {
            analysis = (LegalContractAgentService.ContractAnalysisResult) session.getAttribute("ACTIVE_LEGAL_ANALYSIS");
        }
        if (analysis == null && docId != null) {
            try {
                Long cId = Long.parseLong(docId);
                analysis = legalContractService.getContractAnalysis(cId, user);
            } catch (Exception ignored) {}
        }

        if (analysis == null) {
            return ResponseEntity.badRequest().body(Collections.singletonMap("error", "No active contract analysis found. Please audit an agreement first."));
        }

        String message = (String) request.get("message");
        @SuppressWarnings("unchecked")
        List<Map<String, String>> history = (List<Map<String, String>>) request.get("history");

        String reply = legalAgentService.chatFollowUp(message, analysis, history);
        return ResponseEntity.ok(Map.of("status", "success", "reply", reply));
    }
}








