package com.example.life;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

@RestController
@RequestMapping({"/api/legal/contracts", "/api/lawyer/contracts", "/api/lawyer"})
public class LegalContractLibraryController {

    @Autowired
    private LegalContractService legalContractService;

    private ResponseEntity<?> checkProAccess(User user) {
        if (user == null) {
            return ResponseEntity.status(403).body(Collections.singletonMap("error", "Unauthorized"));
        }
        if (!user.hasPremiumAccess(SubscriptionTier.PRO_COMMANDER)) {
            Map<String, Object> err = new LinkedHashMap<>();
            err.put("error", "UPGRADE_REQUIRED");
            err.put("message", "Pocket Lawyer AI requires Pro Commander tier.");
            err.put("requiredTier", "PRO_COMMANDER");
            return ResponseEntity.status(403).body(err);
        }
        return null;
    }

    /**
     * List all persistent contracts for the authenticated user.
     */
    @GetMapping
    public ResponseEntity<?> listUserContracts(HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        ResponseEntity<?> accessErr = checkProAccess(user);
        if (accessErr != null) return accessErr;

        List<LegalContractDto> contracts = legalContractService.getUserContracts(user);
        return ResponseEntity.ok(contracts);
    }

    /**
     * Retrieve single contract full details (ownership strictly verified).
     */
    @GetMapping("/{id}")
    public ResponseEntity<?> getContractDetails(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        ResponseEntity<?> accessErr = checkProAccess(user);
        if (accessErr != null) return accessErr;

        LegalContractDetailDto detail = legalContractService.getContractDetail(id, user);
        if (detail == null) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Contract not found or access denied."));
        }

        return ResponseEntity.ok(detail);
    }

    /**
     * Preview original contract file safely in-browser.
     */
    @GetMapping("/{id}/preview")
    public ResponseEntity<?> previewOriginalFile(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        ResponseEntity<?> accessErr = checkProAccess(user);
        if (accessErr != null) return accessErr;

        Path path = legalContractService.getOriginalFilePath(id, user);
        if (path == null || !Files.exists(path)) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Original file is not available on disk. Extracted text is preserved."));
        }

        try {
            Resource resource = new UrlResource(path.toUri());
            String contentType = Files.probeContentType(path);
            if (contentType == null) contentType = MediaType.APPLICATION_OCTET_STREAM_VALUE;

            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(contentType))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + path.getFileName().toString() + "\"")
                    .body(resource);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Collections.singletonMap("error", "Failed to stream file: " + e.getMessage()));
        }
    }

    /**
     * Download original contract file safely (ownership strictly verified).
     */
    @GetMapping("/{id}/download")
    public ResponseEntity<?> downloadOriginalFile(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        ResponseEntity<?> accessErr = checkProAccess(user);
        if (accessErr != null) return accessErr;

        Optional<LegalContract> contractOpt = legalContractService.getContractEntity(id, user);
        if (contractOpt.isEmpty()) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Contract not found or access denied."));
        }

        Path path = legalContractService.getOriginalFilePath(id, user);
        if (path == null || !Files.exists(path)) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Original file is no longer on disk."));
        }

        try {
            Resource resource = new UrlResource(path.toUri());
            String downloadName = contractOpt.get().getOriginalFileName() != null ?
                    contractOpt.get().getOriginalFileName() : path.getFileName().toString();

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_OCTET_STREAM)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + downloadName + "\"")
                    .body(resource);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Collections.singletonMap("error", "Failed to download file: " + e.getMessage()));
        }
    }

    /**
     * Generate or view single contract summary.
     */
    @PostMapping("/{id}/summary")
    public ResponseEntity<?> getOrGenerateSingleSummary(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        ResponseEntity<?> accessErr = checkProAccess(user);
        if (accessErr != null) return accessErr;

        String summary = legalContractService.summarizeSingleContract(id, user);
        return ResponseEntity.ok(Map.of("status", "success", "contractId", id, "summary", summary));
    }

    /**
     * Activate a stored contract into the Lawyer AI chat and audit session.
     */
    @PostMapping("/{id}/activate")
    public ResponseEntity<?> activateContractInSession(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        ResponseEntity<?> accessErr = checkProAccess(user);
        if (accessErr != null) return accessErr;

        LegalContractAgentService.ContractAnalysisResult analysis = legalContractService.getContractAnalysis(id, user);
        if (analysis == null) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Contract data could not be retrieved."));
        }

        // Cache in session
        session.setAttribute("ACTIVE_LEGAL_ANALYSIS", analysis);
        session.setAttribute("ACTIVE_LEGAL_ANALYSIS_" + id, analysis);
        session.setAttribute("ACTIVE_LEGAL_ANALYSIS_" + analysis.getDocumentId(), analysis);

        return ResponseEntity.ok(analysis);
    }

    /**
     * Multi-contract or all-contracts batch summary generation.
     */
    @PostMapping("/batch-summary")
    public ResponseEntity<?> generateBatchSummary(@RequestBody Map<String, Object> request, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        ResponseEntity<?> accessErr = checkProAccess(user);
        if (accessErr != null) return accessErr;

        boolean all = Boolean.TRUE.equals(request.get("all"));
        List<Long> contractIds = new ArrayList<>();

        Object idsObj = request.get("contractIds");
        if (idsObj instanceof List) {
            for (Object item : (List<?>) idsObj) {
                if (item instanceof Number) {
                    contractIds.add(((Number) item).longValue());
                } else if (item instanceof String) {
                    try {
                        contractIds.add(Long.parseLong((String) item));
                    } catch (Exception ignored) {}
                }
            }
        }

        String batchSummary = legalContractService.summarizeMultipleContracts(contractIds, all, user);
        return ResponseEntity.ok(Map.of("status", "success", "summary", batchSummary, "count", contractIds.size(), "all", all));
    }

    /**
     * Delete contract from persistent library (strictly ownership-checked).
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteContract(@PathVariable Long id, HttpSession session) {
        User user = (User) session.getAttribute("loggedInUser");
        ResponseEntity<?> accessErr = checkProAccess(user);
        if (accessErr != null) return accessErr;

        boolean deleted = legalContractService.deleteContract(id, user);
        if (!deleted) {
            return ResponseEntity.status(404).body(Collections.singletonMap("error", "Contract not found or access denied."));
        }

        return ResponseEntity.ok(Map.of("status", "success", "message", "Contract deleted successfully."));
    }
}
