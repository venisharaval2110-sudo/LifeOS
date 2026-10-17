package com.example.life;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "legal_contracts")
public class LegalContract {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String contractUuid;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(length = 255)
    private String title;

    @Column(length = 255)
    private String fileName;

    @Column(length = 255)
    private String originalFileName;

    @Column(length = 100)
    private String fileType;

    private long fileSize;

    @Column(length = 150)
    private String documentType;

    @Column(length = 150)
    private String jurisdiction;

    @Column(length = 50)
    private String riskLevel;

    private int totalIssuesCount;

    private int pageCount = 1;

    private LocalDateTime uploadTime;

    private LocalDateTime lastAnalyzedTime;

    @Column(length = 50)
    private String status = "AUDITED"; // AUDITED, STORED, ANALYZED

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String extractedText;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String executiveSummary;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String analysisJson;

    @Lob
    @Column(columnDefinition = "LONGTEXT")
    private String savedDefenseLetter;

    private Long sourceDocumentId;

    public LegalContract() {}

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getContractUuid() { return contractUuid; }
    public void setContractUuid(String contractUuid) { this.contractUuid = contractUuid; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }

    public String getOriginalFileName() { return originalFileName; }
    public void setOriginalFileName(String originalFileName) { this.originalFileName = originalFileName; }

    public String getFileType() { return fileType; }
    public void setFileType(String fileType) { this.fileType = fileType; }

    public long getFileSize() { return fileSize; }
    public void setFileSize(long fileSize) { this.fileSize = fileSize; }

    public String getDocumentType() { return documentType; }
    public void setDocumentType(String documentType) { this.documentType = documentType; }

    public String getJurisdiction() { return jurisdiction; }
    public void setJurisdiction(String jurisdiction) { this.jurisdiction = jurisdiction; }

    public String getRiskLevel() { return riskLevel; }
    public void setRiskLevel(String riskLevel) { this.riskLevel = riskLevel; }

    public int getTotalIssuesCount() { return totalIssuesCount; }
    public void setTotalIssuesCount(int totalIssuesCount) { this.totalIssuesCount = totalIssuesCount; }

    public int getPageCount() { return pageCount; }
    public void setPageCount(int pageCount) { this.pageCount = pageCount; }

    public LocalDateTime getUploadTime() { return uploadTime; }
    public void setUploadTime(LocalDateTime uploadTime) { this.uploadTime = uploadTime; }

    public LocalDateTime getLastAnalyzedTime() { return lastAnalyzedTime; }
    public void setLastAnalyzedTime(LocalDateTime lastAnalyzedTime) { this.lastAnalyzedTime = lastAnalyzedTime; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getExtractedText() { return extractedText; }
    public void setExtractedText(String extractedText) { this.extractedText = extractedText; }

    public String getExecutiveSummary() { return executiveSummary; }
    public void setExecutiveSummary(String executiveSummary) { this.executiveSummary = executiveSummary; }

    public String getAnalysisJson() { return analysisJson; }
    public void setAnalysisJson(String analysisJson) { this.analysisJson = analysisJson; }

    public String getSavedDefenseLetter() { return savedDefenseLetter; }
    public void setSavedDefenseLetter(String savedDefenseLetter) { this.savedDefenseLetter = savedDefenseLetter; }

    public Long getSourceDocumentId() { return sourceDocumentId; }
    public void setSourceDocumentId(Long sourceDocumentId) { this.sourceDocumentId = sourceDocumentId; }
}
