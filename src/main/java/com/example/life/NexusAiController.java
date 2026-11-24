package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.http.MediaType;

import java.util.*;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.io.File;
import jakarta.servlet.http.HttpSession;

@RestController
@RequestMapping("/api/nexus")
public class NexusAiController {

        private final OpenAIService openAIService;
    private final VaultSearchService vaultSearchService;
    private final UserRepository userRepository;
    @Autowired private DocumentRepository documentRepository;
    @Autowired private SecurityLogRepository logRepo;
    @Autowired private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;
    @Autowired private FeatureAccessService featureAccessService;

    @Autowired
    public NexusAiController(OpenAIService openAIService, VaultSearchService vaultSearchService, UserRepository userRepository) {
        this.openAIService = openAIService;
        this.vaultSearchService = vaultSearchService;
        this.userRepository = userRepository;
    }

        private User getAuthenticatedUser(jakarta.servlet.http.HttpSession session) {
        if (session == null) return null;
        Object userObj = session.getAttribute("loggedInUser");
        if (userObj instanceof User) {
            return (User) userObj;
        }
        return null;
    }
    
    private boolean isImageGenerationIntent(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase();
        return lower.startsWith("/imagine") ||
               lower.contains("draw") ||
               lower.contains("generate image") ||
               lower.contains("generate an image") ||
               lower.contains("create a picture") ||
               lower.contains("create an image") ||
               lower.contains("show me a picture of");
    }

    private String formatImageResponse(String imageUrl) {
        return "Here is your image:<br><img src=\"" + imageUrl + "\" alt=\"Generated Image\" style=\"width:100%; border-radius:12px; margin-top:10px; border: 1px solid rgba(139,92,246,0.3);\"/>";
    }

    @GetMapping({"/download/{fileName:.+}", "/api/vault/download/{fileName:.+}"})
    public ResponseEntity<?> downloadVaultFileNexus(@PathVariable("fileName") String fileName, HttpSession session) {
        User sessionUser = getAuthenticatedUser(session);
        if (sessionUser == null) {
            return ResponseEntity.notFound().build();
        }

        try {
            String decodedName = fileName;
            try {
                decodedName = java.net.URLDecoder.decode(fileName, java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception ignored) {}

            // PATH TRAVERSAL DEFENSE: Block any directory traversal tokens
            if (fileName.contains("..") || decodedName.contains("..") ||
                fileName.contains("/") || fileName.contains("\\") ||
                decodedName.contains("/") || decodedName.contains("\\") ||
                fileName.contains("%2e") || fileName.contains("%2E")) {
                return ResponseEntity.badRequest().build();
            }

            List<Document> userDocs = documentRepository.findByUserId(sessionUser.getId());
            Document document = null;
            for (Document d : userDocs) {
                if (d.getFileName() != null && 
                    (d.getFileName().equalsIgnoreCase(decodedName) || d.getFileName().equalsIgnoreCase(fileName))) {
                    document = d;
                    break;
                }
            }
            if (document == null) {
                for (Document d : userDocs) {
                    if (d.getFileName() != null) {
                        String dbName = d.getFileName().toLowerCase();
                        String decLower = decodedName.toLowerCase();
                        if (dbName.endsWith("_" + decLower) || decLower.endsWith("_" + dbName) ||
                            dbName.contains(decLower) || decLower.contains(dbName)) {
                            document = d;
                            break;
                        }
                    }
                }
            }

            boolean isGeneratedBillReport = decodedName.startsWith("bills_report_" + sessionUser.getId() + "_") 
                                         || fileName.startsWith("bills_report_" + sessionUser.getId() + "_");

            if (document == null && !isGeneratedBillReport) {
                return ResponseEntity.notFound().build();
            }

            String targetFileName = (document != null && document.getFileName() != null) ? document.getFileName() : decodedName;
            java.util.List<java.nio.file.Path> searchCandidates = new java.util.ArrayList<>();
            searchCandidates.add(java.nio.file.Paths.get("uploads", targetFileName));
            searchCandidates.add(java.nio.file.Paths.get("uploads/vault", targetFileName));
            searchCandidates.add(java.nio.file.Paths.get("uploads", decodedName));
            searchCandidates.add(java.nio.file.Paths.get("src/main/resources/static/uploads/vault", targetFileName));
            searchCandidates.add(java.nio.file.Paths.get("src/main/resources/static/uploads/vault", decodedName));
            searchCandidates.add(java.nio.file.Paths.get("src/main/resources/static/uploads", targetFileName));
            searchCandidates.add(java.nio.file.Paths.get("src/main/resources/static/downloads", targetFileName));
            searchCandidates.add(java.nio.file.Paths.get(System.getProperty("java.io.tmpdir"), targetFileName));

            java.nio.file.Path targetPath = null;
            for (java.nio.file.Path candidate : searchCandidates) {
                if (java.nio.file.Files.exists(candidate) && java.nio.file.Files.isReadable(candidate) && !java.nio.file.Files.isDirectory(candidate)) {
                    targetPath = candidate;
                    break;
                }
            }

            if (targetPath == null) {
                return ResponseEntity.notFound().build();
            }

            long fileLength = java.nio.file.Files.size(targetPath);
            Resource fileResource = new UrlResource(targetPath.toUri());
            String downloadFileName = (document != null && document.getFileName() != null) ? document.getFileName() : targetPath.getFileName().toString();

            MediaType mediaType = MediaType.APPLICATION_OCTET_STREAM;
            String lower = downloadFileName.toLowerCase();
            if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
                mediaType = MediaType.IMAGE_JPEG;
            } else if (lower.endsWith(".png")) {
                mediaType = MediaType.IMAGE_PNG;
            } else if (lower.endsWith(".pdf")) {
                mediaType = MediaType.APPLICATION_PDF;
            } else {
                try {
                    String probed = java.nio.file.Files.probeContentType(targetPath);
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

    @PostMapping("/realtime/session")
    public ResponseEntity<Map<String, Object>> realtimeSession(HttpSession session) {
        User user = getAuthenticatedUser(session);
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Authentication required."));
        }
        if (!featureAccessService.hasProAccess(user)) {
            return ResponseEntity.status(403).body(Map.of("error", "UPGRADE_REQUIRED", "message", "Realtime AI voice sessions require Pro Commander plan."));
        }
        Map<String, Object> sessionData = openAIService.createRealtimeSession();
        if (sessionData != null) {
            return ResponseEntity.ok(sessionData);
        }
        return ResponseEntity.status(500).body(Map.of("error", "Failed to create realtime session"));
    }
    @PostMapping({"/verify-vault", "/verify-password"})
    public ResponseEntity<Map<String, Object>> verifyVault(@RequestBody Map<String, String> request, HttpSession session) {
        User sessionUser = getAuthenticatedUser(session);
        if (sessionUser == null) return ResponseEntity.status(401).body(Map.of("success", false));
        
        User dbUser = userRepository.findById(sessionUser.getId()).orElse(sessionUser);
        String pin = request.get("password");
        if (pin == null || pin.isBlank()) {
            pin = request.get("pin");
        }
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
            session.setAttribute("vaultUnlocked", true);
            session.setAttribute("vault_unlocked", true);
            session.setAttribute("isFakeVault", true);
            if (logRepo != null) {
                logRepo.save(new SecurityLog("Duress Protocol activated: Stealth key override triggered for " + dbUser.getEmail(), "CRIT", dbUser));
            }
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
            session.setAttribute("isFakeVault", false);
            return ResponseEntity.ok(Map.of("success", true));
        }
        
        return ResponseEntity.ok(Map.of("success", false));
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

    @PostMapping("/lock-vault")
    public ResponseEntity<Map<String, Object>> lockVaultNexus(HttpSession session) {
        if (session != null) {
            session.removeAttribute("vaultUnlocked");
            session.removeAttribute("vault_unlocked");
            session.setAttribute("vaultUnlocked", false);
            session.setAttribute("vault_unlocked", false);
        }
        return ResponseEntity.ok(Map.of("success", true));
    }

    @GetMapping("/vault-status")
    public ResponseEntity<Map<String, Object>> vaultStatus(HttpSession session) {
        boolean isVaultUnlocked = session != null && (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked")));
        return ResponseEntity.ok(Map.of("unlocked", isVaultUnlocked));
    }

    @PostMapping("/chat")
    public ResponseEntity<Map<String, Object>> chat(@RequestBody Map<String, String> request, HttpSession session) {
        String prompt = request.get("prompt");
        String voiceReplyStr = request.get("voiceReply");
        boolean wantVoiceReply = "true".equalsIgnoreCase(voiceReplyStr);
        String vaultAccessStr = request.get("vaultAccessGranted");
        boolean vaultAccessRequested = "true".equalsIgnoreCase(vaultAccessStr);
        boolean isVaultUnlockedInSession = session != null && (Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")) || Boolean.TRUE.equals(session.getAttribute("vault_unlocked")));
        boolean vaultAccessGranted = vaultAccessRequested || isVaultUnlockedInSession;
        
        String responseText = null;
        String vaultContext = null;
        
        User user = getAuthenticatedUser(session);
        if (vaultAccessGranted) {
            if (user != null && featureAccessService.hasCommanderAccess(user)) {
                vaultContext = vaultSearchService.searchVault(user.getId(), prompt);
            } else if (user != null && !featureAccessService.hasCommanderAccess(user)) {
                // Free user without active trial cannot query vault data directly via AI
                vaultAccessGranted = false;
                vaultContext = null;
            }
        }
        

        
        @SuppressWarnings("unchecked")
        List<Map<String, String>> history = (List<Map<String, String>>) session.getAttribute("chatHistory");
        if (history == null) {
            history = new ArrayList<>();
        }
        
        // TEMPORARY WIPE: Clear bloated sessions from the 642,900 token crash
        boolean corrupted = false;
        for (Map<String, String> msg : history) {
            if (msg.get("content") != null && msg.get("content").length() > 10000) {
                corrupted = true;
                break;
            }
        }
        if (corrupted) {
            history.clear();
            session.removeAttribute("chatHistory");
        }

        if (responseText == null) {
            responseText = openAIService.chatCompletion(prompt, request.get("mode"), wantVoiceReply, vaultContext, vaultAccessGranted, user != null ? user.getId() : null, history, session);
        }

        if (responseText != null) {
             String safePrompt = prompt != null && prompt.length() > 1000 ? prompt.substring(0, 1000) + "... [Truncated to save context window]" : prompt;
             String safeResponse = responseText != null && responseText.length() > 1000 ? responseText.substring(0, 1000) + "... [Truncated to save context window]" : responseText;
             history.add(Map.of("role", "user", "content", safePrompt));
             history.add(Map.of("role", "assistant", "content", safeResponse));
             if (history.size() > 10) {
                 history = new ArrayList<>(history.subList(history.size() - 10, history.size()));
             }
             session.setAttribute("chatHistory", history);
        }

        if (responseText == null || responseText.trim().isEmpty()) {
            responseText = "I apologize, but I could not retrieve the information at this moment. Please verify your query and try again.";
        }

        String displayText = responseText;
        String ttsText = responseText;
        if (wantVoiceReply && responseText.contains("|||TTS|||")) {
            String[] parts = responseText.split("\\|\\|\\|TTS\\|\\|\\|");
            displayText = parts[0].trim();
            ttsText = parts.length > 1 ? parts[1].trim() : displayText;
        } else if (!wantVoiceReply && responseText.contains("|||TTS|||")) {
            // Just in case it generates it without voiceReply flag
            displayText = responseText.split("\\|\\|\\|TTS\\|\\|\\|")[0].trim();
        }
        
        Map<String, Object> responseBody = new HashMap<>();
        responseBody.put("response", displayText);
        responseBody.put("ttsText", ttsText);
        
        if (wantVoiceReply) {
            // Remove HTML tags for TTS if it's an image response, or just speak a generic success.
            
            if (ttsText.contains("<img src=")) {
                ttsText = "Here is the image you requested. I hope you like it!";
            }
            byte[] speechBytes = openAIService.generateSpeech(ttsText);
            if (speechBytes != null) {
                String audioBase64 = Base64.getEncoder().encodeToString(speechBytes);
                responseBody.put("audioBase64", audioBase64);
                responseBody.put("mimeType", "audio/mpeg");
            }
        }
        return ResponseEntity.ok(responseBody);
    }

    @PostMapping("/vision")
    public ResponseEntity<Map<String, ?>> vision(@RequestBody Map<String, String> request, HttpSession session) {
        User user = getAuthenticatedUser(session);
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Authentication required."));
        }
        if (!featureAccessService.hasCommanderAccess(user)) {
            return ResponseEntity.status(403).body(Map.of("error", "UPGRADE_REQUIRED", "message", "GPT-4o Vision analysis requires Commander or Pro Commander tier."));
        }
        String prompt = request.get("prompt");
        String imageBase64 = request.get("image");
        String response = openAIService.analyzeImage(prompt, imageBase64);
        return ResponseEntity.ok(Map.of("response", response != null ? response : "No response generated."));
    }

    @PostMapping("/imagine")
    public ResponseEntity<Map<String, ?>> imagine(@RequestBody Map<String, String> request, HttpSession session) {
        User user = getAuthenticatedUser(session);
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Authentication required."));
        }
        if (!featureAccessService.hasProAccess(user)) {
            return ResponseEntity.status(403).body(Map.of("error", "UPGRADE_REQUIRED", "message", "DALL-E 3 Image Generation requires Pro Commander tier."));
        }
        String prompt = request.get("prompt");
        String imageUrl = openAIService.generateImage(prompt);
        
        if (imageUrl != null) {
            return ResponseEntity.ok(Map.of("response", formatImageResponse(imageUrl)));
        } else {
            return ResponseEntity.status(500).body(Map.of("error", "Image generation failed."));
        }
    }

    @PostMapping(value = "/voice", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<Map<String, Object>> voice(@RequestParam("audio") MultipartFile audioFile, HttpSession session) {
        User user = getAuthenticatedUser(session);
        if (user == null) {
            return ResponseEntity.status(401).body(Map.of("error", "Authentication required."));
        }
        if (!featureAccessService.hasCommanderAccess(user)) {
            return ResponseEntity.status(403).body(Map.of("error", "UPGRADE_REQUIRED", "message", "Voice processing requires Commander or Pro Commander tier."));
        }
        try {
            byte[] audioBytes = audioFile.getBytes();
            String filename = audioFile.getOriginalFilename() != null ? audioFile.getOriginalFilename() : "voice.webm";
            
            // Transcription ONLY
            String transcript = openAIService.transcribeAudio(audioBytes, filename);
            Map<String, Object> response = new HashMap<>();
            response.put("transcript", transcript != null ? transcript : "");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            e.printStackTrace();
            return ResponseEntity.ok(Map.of("transcript", ""));
        }
    }
}


















