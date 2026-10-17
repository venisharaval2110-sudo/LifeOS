package com.example.life;

import java.time.format.DateTimeFormatter;

public class LegalContractDto {
    private Long id;
    private String contractUuid;
    private String title;
    private String originalFileName;
    private String fileType;
    private long fileSize;
    private String documentType;
    private String jurisdiction;
    private String riskLevel;
    private int totalIssuesCount;
    private int pageCount;
    private String uploadTimeFormatted;
    private String lastAnalyzedTimeFormatted;
    private String status;
    private String executiveSummaryPreview;
    private boolean hasOriginalFile;
    private boolean hasExtractedText;
    private String category;
    private String categoryDisplayName;
    private Long uploadTimestamp;
    private String uploadDateIso;

    public LegalContractDto() {}

    public static LegalContractDto fromEntity(LegalContract c, boolean hasOriginalFile) {
        LegalContractDto dto = new LegalContractDto();
        dto.setId(c.getId());
        dto.setContractUuid(c.getContractUuid());
        dto.setTitle(c.getTitle() != null && !c.getTitle().isBlank() ? c.getTitle() : c.getOriginalFileName());
        dto.setOriginalFileName(c.getOriginalFileName());
        dto.setFileType(c.getFileType());
        dto.setFileSize(c.getFileSize());
        dto.setDocumentType(c.getDocumentType() != null ? c.getDocumentType() : "Agreement");
        dto.setJurisdiction(c.getJurisdiction() != null ? c.getJurisdiction() : "Common Law");
        dto.setRiskLevel(c.getRiskLevel() != null ? c.getRiskLevel() : "EVALUATED");
        dto.setTotalIssuesCount(c.getTotalIssuesCount());
        dto.setPageCount(c.getPageCount());

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("MMM dd, yyyy HH:mm");
        dto.setUploadTimeFormatted(c.getUploadTime() != null ? c.getUploadTime().format(fmt) : "");
        dto.setLastAnalyzedTimeFormatted(c.getLastAnalyzedTime() != null ? c.getLastAnalyzedTime().format(fmt) : "");
        dto.setStatus(c.getStatus() != null ? c.getStatus() : "AUDITED");

        if (c.getUploadTime() != null) {
            dto.setUploadTimestamp(c.getUploadTime().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli());
            dto.setUploadDateIso(c.getUploadTime().toLocalDate().toString());
        } else {
            dto.setUploadTimestamp(0L);
            dto.setUploadDateIso("");
        }

        String docType = c.getDocumentType() != null ? c.getDocumentType().trim() : "";
        String titleStr = c.getTitle() != null ? c.getTitle() : "";
        String origFileStr = c.getOriginalFileName() != null ? c.getOriginalFileName() : "";
        String combined = (docType + " " + titleStr + " " + origFileStr).toLowerCase(java.util.Locale.ROOT);

        String cat;
        String catDisplay;
        if (combined.contains("nda") || combined.contains("non-disclosure") || combined.contains("nondisclosure") || combined.contains("confidentiality")) {
            cat = "NDA";
            catDisplay = "NDA / Non-Disclosure Agreement";
        } else if (combined.contains("contractor") || combined.contains("subcontractor") || combined.contains("freelance") || combined.contains("independent contractor")) {
            cat = "CONTRACTOR";
            catDisplay = "Contractor Agreement";
        } else if (combined.contains("service") || combined.contains("maintenance") || combined.contains("vendor") || combined.contains("consulting") || combined.contains("msa")) {
            cat = "SERVICE";
            catDisplay = "Service Agreement";
        } else if (docType.isEmpty() || docType.equalsIgnoreCase("unclassified") || docType.equalsIgnoreCase("unknown") || docType.equalsIgnoreCase("undetermined")) {
            cat = "UNCLASSIFIED";
            catDisplay = "Unclassified Documents";
        } else {
            cat = "OTHER";
            catDisplay = "Other Agreements";
        }
        dto.setCategory(cat);
        dto.setCategoryDisplayName(catDisplay);

        String summary = c.getExecutiveSummary();
        if (summary != null && summary.length() > 180) {
            dto.setExecutiveSummaryPreview(summary.substring(0, 180) + "...");
        } else {
            dto.setExecutiveSummaryPreview(summary != null ? summary : "");
        }

        dto.setHasOriginalFile(hasOriginalFile);
        dto.setHasExtractedText(c.getExtractedText() != null && !c.getExtractedText().trim().isEmpty());
        return dto;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getContractUuid() { return contractUuid; }
    public void setContractUuid(String contractUuid) { this.contractUuid = contractUuid; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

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

    public String getUploadTimeFormatted() { return uploadTimeFormatted; }
    public void setUploadTimeFormatted(String uploadTimeFormatted) { this.uploadTimeFormatted = uploadTimeFormatted; }

    public String getLastAnalyzedTimeFormatted() { return lastAnalyzedTimeFormatted; }
    public void setLastAnalyzedTimeFormatted(String lastAnalyzedTimeFormatted) { this.lastAnalyzedTimeFormatted = lastAnalyzedTimeFormatted; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getExecutiveSummaryPreview() { return executiveSummaryPreview; }
    public void setExecutiveSummaryPreview(String executiveSummaryPreview) { this.executiveSummaryPreview = executiveSummaryPreview; }

    public boolean isHasOriginalFile() { return hasOriginalFile; }
    public void setHasOriginalFile(boolean hasOriginalFile) { this.hasOriginalFile = hasOriginalFile; }

    public boolean isHasExtractedText() { return hasExtractedText; }
    public void setHasExtractedText(boolean hasExtractedText) { this.hasExtractedText = hasExtractedText; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getCategoryDisplayName() { return categoryDisplayName; }
    public void setCategoryDisplayName(String categoryDisplayName) { this.categoryDisplayName = categoryDisplayName; }

    public Long getUploadTimestamp() { return uploadTimestamp; }
    public void setUploadTimestamp(Long uploadTimestamp) { this.uploadTimestamp = uploadTimestamp; }

    public String getUploadDateIso() { return uploadDateIso; }
    public void setUploadDateIso(String uploadDateIso) { this.uploadDateIso = uploadDateIso; }
}
