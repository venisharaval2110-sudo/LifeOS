package com.example.life;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class LegalContractService {

    @Autowired
    private LegalContractRepository legalContractRepo;

    @Autowired
    private DocumentRepository documentRepo;

    @Autowired
    private LegalContractAgentService legalAgentService;

    @Autowired
    private LegalDocumentParserService parserService;

    private final Path rootLocation = Paths.get("src/main/resources/static/uploads/vault").toAbsolutePath().normalize();

    private final ObjectMapper objectMapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public LegalContractService() {
        try {
            Files.createDirectories(rootLocation);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /**
     * Persistently store an uploaded and audited contract.
     */
    public LegalContract saveContract(User user, MultipartFile file,
                                       LegalContractAgentService.ContractAnalysisResult analysis,
                                       String extractedText) {
        if (user == null || analysis == null) return null;

        try {
            String originalName = "contract.txt";
            long fileSize = 0L;
            String fileType = "text/plain";
            String savedFileName = null;

            if (file != null && !file.isEmpty()) {
                originalName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "contract.txt";
                originalName = Paths.get(originalName).getFileName().toString().replaceAll("[/\\\\]", "");
                fileSize = file.getSize();
                fileType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";

                // Secure unique file name
                savedFileName = UUID.randomUUID().toString().substring(0, 8) + "_" + originalName;
                Path targetPath = rootLocation.resolve(savedFileName).normalize();

                // Path traversal check
                if (targetPath.startsWith(rootLocation)) {
                    Files.copy(file.getInputStream(), targetPath, StandardCopyOption.REPLACE_EXISTING);
                } else {
                    savedFileName = null;
                }
            }

            LegalContract contract = new LegalContract();
            contract.setUser(user);
            contract.setContractUuid(UUID.randomUUID().toString());

            String title = originalName;
            if (analysis.getDocumentProfile() != null &&
                analysis.getDocumentProfile().getTitle() != null &&
                !analysis.getDocumentProfile().getTitle().isBlank() &&
                !analysis.getDocumentProfile().getTitle().equalsIgnoreCase("Untitled Agreement")) {
                title = analysis.getDocumentProfile().getTitle();
            }
            contract.setTitle(title);
            contract.setFileName(savedFileName);
            contract.setOriginalFileName(originalName);
            contract.setFileType(fileType);
            contract.setFileSize(fileSize);
            contract.setDocumentType(analysis.getDocumentType() != null ? analysis.getDocumentType() : "Contract");
            contract.setJurisdiction(analysis.getJurisdiction());
            contract.setRiskLevel(analysis.getRiskLevel());
            contract.setTotalIssuesCount(analysis.getTotalIssuesCount());
            contract.setPageCount(analysis.getPageCount());
            contract.setUploadTime(LocalDateTime.now());
            contract.setLastAnalyzedTime(LocalDateTime.now());
            contract.setStatus("AUDITED");
            contract.setExtractedText(extractedText != null ? extractedText : analysis.getFullAnalyzedText());
            contract.setExecutiveSummary(analysis.getExecutiveSummary());
            contract.setSavedDefenseLetter(analysis.getDraftedCorrectionLetter());

            try {
                contract.setAnalysisJson(objectMapper.writeValueAsString(analysis));
            } catch (Exception e) {
                System.err.println("[LegalContractService] Failed to serialize analysisJson: " + e.getMessage());
            }

            LegalContract saved = legalContractRepo.save(contract);
            analysis.setDocumentId(saved.getId().toString());
            return saved;
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * Inspects historical Document records in Vault and indexes any contracts/agreements not yet recorded.
     */
    public void recoverHistoricalContracts(User user) {
        if (user == null || user.getId() == null) return;
        try {
            List<Document> docs = documentRepo.findByUserId(user.getId());
            for (Document d : docs) {
                if (d.getFileName() == null) continue;
                String lower = d.getFileName().toLowerCase(Locale.ROOT);
                boolean isContract = "CONTRACT".equalsIgnoreCase(d.getCategory()) ||
                                     lower.contains("contract") ||
                                     lower.contains("agreement") ||
                                     lower.contains("lease") ||
                                     lower.contains("nda") ||
                                     lower.contains("terms") ||
                                     lower.contains("service") ||
                                     lower.contains("certificate");

                if (isContract) {
                    Optional<LegalContract> existing = legalContractRepo.findByUserIdAndSourceDocumentId(user.getId(), d.getId());
                    if (existing.isEmpty()) {
                        // Ingest as historical contract
                        LegalContract contract = new LegalContract();
                        contract.setUser(user);
                        contract.setContractUuid(UUID.randomUUID().toString());
                        contract.setSourceDocumentId(d.getId());
                        contract.setFileName(d.getFileName());
                        
                        String displayName = d.getFileName();
                        if (displayName.contains("_") && displayName.indexOf('_') <= 9) {
                            displayName = displayName.substring(displayName.indexOf('_') + 1);
                        }
                        contract.setOriginalFileName(displayName);
                        contract.setTitle(displayName);
                        contract.setFileType(d.getFileType() != null ? d.getFileType() : "application/pdf");
                        contract.setFileSize(d.getFileSize());
                        contract.setUploadTime(d.getUploadTime() != null ? d.getUploadTime() : LocalDateTime.now());
                        contract.setLastAnalyzedTime(LocalDateTime.now());
                        contract.setStatus("STORED");

                        // Attempt to parse text if file exists on disk
                        Path filePath = rootLocation.resolve(d.getFileName()).normalize();
                        if (Files.exists(filePath) && filePath.startsWith(rootLocation)) {
                            try {
                                LegalDocumentParserService.ExtractedDocument extracted = parserService.parsePath(filePath, displayName);
                                if (extracted.getFullText() != null && !extracted.getFullText().isBlank()) {
                                    contract.setExtractedText(extracted.getFullText());
                                    contract.setPageCount(extracted.getPageCount());

                                    // Run quick deterministic analysis
                                    LegalContractAgentService.ContractAnalysisResult analysis =
                                            legalAgentService.analyzeExtractedDocument(extracted, null, user.getId());
                                    contract.setDocumentType(analysis.getDocumentType());
                                    contract.setJurisdiction(analysis.getJurisdiction());
                                    contract.setRiskLevel(analysis.getRiskLevel());
                                    contract.setTotalIssuesCount(analysis.getTotalIssuesCount());
                                    contract.setExecutiveSummary(analysis.getExecutiveSummary());
                                    contract.setAnalysisJson(objectMapper.writeValueAsString(analysis));
                                    contract.setSavedDefenseLetter(analysis.getDraftedCorrectionLetter());
                                    contract.setStatus("AUDITED");
                                }
                            } catch (Exception ex) {
                                System.err.println("[LegalContractService] Error recovering historical file " + d.getFileName() + ": " + ex.getMessage());
                            }
                        }

                        if (contract.getDocumentType() == null) {
                            contract.setDocumentType("Legal Agreement");
                            contract.setJurisdiction("General Common Law");
                            contract.setRiskLevel("LOW");
                            contract.setExecutiveSummary("Historical vault document indexed into Contract Library.");
                        }

                        legalContractRepo.save(contract);
                    }
                }
            }
        } catch (Exception e) {
            System.err.println("[LegalContractService] Historical recovery encountered an error: " + e.getMessage());
        }
    }

    /**
     * Retrieve all contracts belonging to current user (with ownership validation).
     */
    public List<LegalContractDto> getUserContracts(User user) {
        if (user == null) return Collections.emptyList();
        recoverHistoricalContracts(user);

        List<LegalContract> list = legalContractRepo.findByUserIdOrderByUploadTimeDesc(user.getId());
        return list.stream().map(c -> {
            boolean hasOriginal = false;
            if (c.getFileName() != null) {
                Path p = rootLocation.resolve(c.getFileName()).normalize();
                hasOriginal = Files.exists(p) && p.startsWith(rootLocation);
            }
            return LegalContractDto.fromEntity(c, hasOriginal);
        }).collect(Collectors.toList());
    }

    /**
     * Retrieve single contract detail with strict user ownership validation.
     */
    public LegalContractDetailDto getContractDetail(Long id, User user) {
        if (id == null || user == null) return null;
        Optional<LegalContract> opt = legalContractRepo.findByIdAndUserId(id, user.getId());
        if (opt.isEmpty()) return null;

        LegalContract c = opt.get();
        boolean hasOriginal = false;
        if (c.getFileName() != null) {
            Path p = rootLocation.resolve(c.getFileName()).normalize();
            hasOriginal = Files.exists(p) && p.startsWith(rootLocation);
        }

        LegalContractDetailDto detail = new LegalContractDetailDto();
        detail.setContract(LegalContractDto.fromEntity(c, hasOriginal));
        detail.setExtractedText(c.getExtractedText());
        detail.setExecutiveSummary(c.getExecutiveSummary());
        detail.setSavedDefenseLetter(c.getSavedDefenseLetter());

        // Parse analysisJson if present
        if (c.getAnalysisJson() != null && !c.getAnalysisJson().isBlank()) {
            try {
                LegalContractAgentService.ContractAnalysisResult res =
                        objectMapper.readValue(c.getAnalysisJson(), LegalContractAgentService.ContractAnalysisResult.class);
                detail.setDocumentProfile(res.getDocumentProfile());
                detail.setDetectedIssues(res.getDetectedIssues());
                detail.setVerifiedCitations(res.getVerifiedCitations());
            } catch (Exception e) {
                System.err.println("[LegalContractService] Error deserializing analysisJson: " + e.getMessage());
            }
        }

        if (detail.getDocumentProfile() == null) {
            LegalContractAgentService.DocumentProfile prof = new LegalContractAgentService.DocumentProfile();
            prof.setTitle(c.getTitle());
            prof.setJurisdiction(c.getJurisdiction());
            detail.setDocumentProfile(prof);
        }

        return detail;
    }

    /**
     * Reconstruct ContractAnalysisResult for document-specific chat and actions.
     */
    public LegalContractAgentService.ContractAnalysisResult getContractAnalysis(Long id, User user) {
        if (id == null || user == null) return null;
        Optional<LegalContract> opt = legalContractRepo.findByIdAndUserId(id, user.getId());
        if (opt.isEmpty()) return null;

        LegalContract c = opt.get();
        if (c.getAnalysisJson() != null && !c.getAnalysisJson().isBlank()) {
            try {
                LegalContractAgentService.ContractAnalysisResult res =
                        objectMapper.readValue(c.getAnalysisJson(), LegalContractAgentService.ContractAnalysisResult.class);
                res.setDocumentId(c.getId().toString());
                if (res.getFullAnalyzedText() == null || res.getFullAnalyzedText().isBlank()) {
                    res.setFullAnalyzedText(c.getExtractedText());
                }
                return res;
            } catch (Exception e) {
                System.err.println("[LegalContractService] Error reading analysis JSON: " + e.getMessage());
            }
        }

        // Reconstruct from extracted text if analysisJson missing
        if (c.getExtractedText() != null && !c.getExtractedText().isBlank()) {
            LegalDocumentParserService.ExtractedDocument doc =
                    parserService.createFromText(c.getExtractedText(), c.getOriginalFileName(), c.getPageCount());
            LegalContractAgentService.ContractAnalysisResult res =
                    legalAgentService.analyzeExtractedDocument(doc, c.getJurisdiction(), user.getId());
            res.setDocumentId(c.getId().toString());
            try {
                c.setAnalysisJson(objectMapper.writeValueAsString(res));
                legalContractRepo.save(c);
            } catch (Exception ignored) {}
            return res;
        }

        return null;
    }

    /**
     * Retrieve original file path for preview or download (strictly ownership-checked & sanitized).
     */
    public Path getOriginalFilePath(Long id, User user) {
        if (id == null || user == null) return null;
        Optional<LegalContract> opt = legalContractRepo.findByIdAndUserId(id, user.getId());
        if (opt.isEmpty()) return null;

        LegalContract c = opt.get();
        if (c.getFileName() == null || c.getFileName().isBlank()) return null;

        Path target = rootLocation.resolve(c.getFileName()).normalize();
        if (target.startsWith(rootLocation) && Files.exists(target)) {
            return target;
        }
        return null;
    }

    /**
     * Retrieve single contract entity with ownership check.
     */
    public Optional<LegalContract> getContractEntity(Long id, User user) {
        if (id == null || user == null) return Optional.empty();
        return legalContractRepo.findByIdAndUserId(id, user.getId());
    }

    /**
     * Summarize a single contract.
     */
    public String summarizeSingleContract(Long id, User user) {
        if (id == null || user == null) return "Unauthorized or invalid document.";
        LegalContractAgentService.ContractAnalysisResult analysis = getContractAnalysis(id, user);
        if (analysis == null) {
            return "Contract content could not be retrieved from the persistent library.";
        }
        String summary = legalAgentService.generateContractSummary(analysis);
        // Persist executive summary if not already set
        Optional<LegalContract> opt = legalContractRepo.findByIdAndUserId(id, user.getId());
        if (opt.isPresent()) {
            LegalContract c = opt.get();
            if (c.getExecutiveSummary() == null || c.getExecutiveSummary().isBlank()) {
                c.setExecutiveSummary(summary);
                legalContractRepo.save(c);
            }
        }
        return summary;
    }

    /**
     * Multi-document summary generation with source attribution and cross-document analysis.
     */
    public String summarizeMultipleContracts(List<Long> contractIds, boolean all, User user) {
        if (user == null) return "Unauthorized.";

        List<LegalContract> contracts;
        if (all) {
            contracts = legalContractRepo.findByUserIdOrderByUploadTimeDesc(user.getId());
        } else {
            if (contractIds == null || contractIds.isEmpty()) {
                return "Please select at least one contract to summarize.";
            }
            // Strict IDOR prevention: only contracts belonging to user are retrieved
            contracts = legalContractRepo.findByIdInAndUserId(contractIds, user.getId());
        }

        if (contracts.isEmpty()) {
            return "No eligible contracts found in your persistent library.";
        }

        List<LegalContractAgentService.ContractAnalysisResult> analyses = new ArrayList<>();
        for (LegalContract c : contracts) {
            LegalContractAgentService.ContractAnalysisResult a = getContractAnalysis(c.getId(), user);
            if (a != null) {
                analyses.add(a);
            }
        }

        if (analyses.isEmpty()) {
            return "The selected contracts contain no extractable text or analysis records.";
        }

        return legalAgentService.generateBatchContractsSummary(analyses);
    }

    /**
     * Delete contract with strict ownership check.
     */
    public boolean deleteContract(Long id, User user) {
        if (id == null || user == null) return false;
        Optional<LegalContract> opt = legalContractRepo.findByIdAndUserId(id, user.getId());
        if (opt.isEmpty()) return false;

        LegalContract c = opt.get();
        if (c.getFileName() != null) {
            try {
                Path p = rootLocation.resolve(c.getFileName()).normalize();
                if (p.startsWith(rootLocation)) {
                    Files.deleteIfExists(p);
                }
            } catch (Exception e) {
                System.err.println("[LegalContractService] Failed to delete disk file: " + e.getMessage());
            }
        }

        legalContractRepo.delete(c);
        return true;
    }
}
