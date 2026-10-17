package com.example.life;

import java.util.ArrayList;
import java.util.List;

public class LegalContractDetailDto {
    private LegalContractDto contract;
    private String extractedText;
    private String executiveSummary;
    private LegalContractAgentService.DocumentProfile documentProfile;
    private List<LegalContractAgentService.RiskIssue> detectedIssues = new ArrayList<>();
    private List<LegalKnowledgeBaseService.LegalCitation> verifiedCitations = new ArrayList<>();
    private String savedDefenseLetter;

    public LegalContractDetailDto() {}

    public LegalContractDto getContract() { return contract; }
    public void setContract(LegalContractDto contract) { this.contract = contract; }

    public String getExtractedText() { return extractedText; }
    public void setExtractedText(String extractedText) { this.extractedText = extractedText; }

    public String getExecutiveSummary() { return executiveSummary; }
    public void setExecutiveSummary(String executiveSummary) { this.executiveSummary = executiveSummary; }

    public LegalContractAgentService.DocumentProfile getDocumentProfile() { return documentProfile; }
    public void setDocumentProfile(LegalContractAgentService.DocumentProfile documentProfile) { this.documentProfile = documentProfile; }

    public List<LegalContractAgentService.RiskIssue> getDetectedIssues() { return detectedIssues; }
    public void setDetectedIssues(List<LegalContractAgentService.RiskIssue> detectedIssues) { this.detectedIssues = detectedIssues; }

    public List<LegalKnowledgeBaseService.LegalCitation> getVerifiedCitations() { return verifiedCitations; }
    public void setVerifiedCitations(List<LegalKnowledgeBaseService.LegalCitation> verifiedCitations) { this.verifiedCitations = verifiedCitations; }

    public String getSavedDefenseLetter() { return savedDefenseLetter; }
    public void setSavedDefenseLetter(String savedDefenseLetter) { this.savedDefenseLetter = savedDefenseLetter; }
}
