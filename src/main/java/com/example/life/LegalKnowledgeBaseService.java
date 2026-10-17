package com.example.life;

import org.springframework.stereotype.Service;
import java.util.*;

@Service
public class LegalKnowledgeBaseService {

    public static class LegalCitation {
        private String jurisdiction;
        private String statute;
        private String section;
        private String authorityTitle;
        private String principle;
        private String verificationStatus; // VERIFIED_PRIMARY_STATUTE, VERIFIED_PRECEDENT, PROVISIONAL_PRINCIPLE
        private String officialReference;

        public LegalCitation() {}

        public LegalCitation(String jurisdiction, String statute, String section, String authorityTitle, 
                             String principle, String verificationStatus, String officialReference) {
            this.jurisdiction = jurisdiction;
            this.statute = statute;
            this.section = section;
            this.authorityTitle = authorityTitle;
            this.principle = principle;
            this.verificationStatus = verificationStatus;
            this.officialReference = officialReference;
        }

        public String getJurisdiction() { return jurisdiction; }
        public void setJurisdiction(String jurisdiction) { this.jurisdiction = jurisdiction; }

        public String getStatute() { return statute; }
        public void setStatute(String statute) { this.statute = statute; }

        public String getSection() { return section; }
        public void setSection(String section) { this.section = section; }

        public String getAuthorityTitle() { return authorityTitle; }
        public void setAuthorityTitle(String authorityTitle) { this.authorityTitle = authorityTitle; }

        public String getPrinciple() { return principle; }
        public void setPrinciple(String principle) { this.principle = principle; }

        public String getVerificationStatus() { return verificationStatus; }
        public void setVerificationStatus(String verificationStatus) { this.verificationStatus = verificationStatus; }

        public String getOfficialReference() { return officialReference; }
        public void setOfficialReference(String officialReference) { this.officialReference = officialReference; }
    }

    private final List<LegalCitation> knowledgeBase = new ArrayList<>();

    public LegalKnowledgeBaseService() {
        initKnowledgeBase();
    }

    private void initKnowledgeBase() {
        // ================= INDIA =================
        knowledgeBase.add(new LegalCitation(
            "India",
            "Indian Contract Act, 1872",
            "Section 27",
            "Agreement in restraint of trade, void",
            "Every agreement by which anyone is restrained from exercising a lawful profession, trade or business of any kind, is to that extent void. Post-employment non-compete clauses are generally unenforceable under Indian law.",
            "VERIFIED_PRIMARY_STATUTE",
            "Indian Contract Act, 1872 (Act No. 9 of 1872)"
        ));

        knowledgeBase.add(new LegalCitation(
            "India",
            "Indian Contract Act, 1872",
            "Section 74",
            "Compensation for breach of contract where penalty stipulated for",
            "Where a contract stipulates a sum named as penalty for breach, the aggrieved party is entitled only to reasonable compensation not exceeding the amount so named, regardless of proof of actual damage. Unreasonable or excessive penalty clauses are uncollectible.",
            "VERIFIED_PRIMARY_STATUTE",
            "Indian Contract Act, 1872, Sec 74"
        ));

        knowledgeBase.add(new LegalCitation(
            "India",
            "Indian Contract Act, 1872",
            "Section 28",
            "Agreements in restraint of legal proceedings, void",
            "Every agreement which wholly or partially restricts any party from enforcing their rights by the usual legal proceedings in ordinary tribunals, or which limits the time within which they may enforce rights, is void.",
            "VERIFIED_PRIMARY_STATUTE",
            "Indian Contract Act, 1872, Sec 28"
        ));

        knowledgeBase.add(new LegalCitation(
            "India",
            "Consumer Protection Act, 2019",
            "Section 2(46)",
            "Definition of Unfair Contract",
            "A contract between a consumer and a manufacturer/service provider having terms that cause significant change in rights, including excessive security deposits, imposing unreasonable penalties, refusing early termination, or unilateral termination rights.",
            "VERIFIED_PRIMARY_STATUTE",
            "Consumer Protection Act, 2019, Sec 2(46)"
        ));

        knowledgeBase.add(new LegalCitation(
            "India",
            "Copyright Act, 1957",
            "Section 19",
            "Mode of assignment of copyright",
            "An assignment of copyright is valid only if in writing signed by the assignor. It must specify the work, identify the specific rights assigned, duration, and territorial extent. If duration is not stated, it is deemed to be 5 years; if territorial extent is not stated, it is deemed to be India.",
            "VERIFIED_PRIMARY_STATUTE",
            "Copyright Act, 1957 (Act No. 14 of 1957), Sec 19"
        ));

        knowledgeBase.add(new LegalCitation(
            "India",
            "Copyright Act, 1957",
            "Section 57",
            "Author's special rights (Moral Rights)",
            "The author retains the right to claim authorship (paternity) and to restrain or claim damages in respect of any distortion, mutilation, or other modification of the work prejudicial to their honor or reputation, even after assignment.",
            "VERIFIED_PRIMARY_STATUTE",
            "Copyright Act, 1957, Sec 57"
        ));

        knowledgeBase.add(new LegalCitation(
            "India",
            "Transfer of Property Act, 1882",
            "Section 106",
            "Duration of certain leases in absence of written contract or local usage",
            "In the absence of a contract to the contrary, a lease of immovable property for agricultural or manufacturing purposes is terminable by 6 months notice, and for other purposes (residential/commercial) by 15 days notice expiring with the end of a month of tenancy.",
            "VERIFIED_PRIMARY_STATUTE",
            "Transfer of Property Act, 1882, Sec 106"
        ));

        knowledgeBase.add(new LegalCitation(
            "India",
            "Digital Personal Data Protection Act, 2023",
            "Section 6",
            "Consent for personal data processing",
            "Consent given by data principal must be free, specific, informed, unconditional, and unambiguous with clear affirmative action, limited to the processing of personal data necessary for specified purpose.",
            "VERIFIED_PRIMARY_STATUTE",
            "DPDP Act, 2023, Sec 6"
        ));

        // ================= UNITED STATES =================
        knowledgeBase.add(new LegalCitation(
            "United States",
            "Uniform Commercial Code",
            "UCC § 2-302",
            "Unconscionable Contract or Clause",
            "If the court as a matter of law finds the contract or any clause of the contract to have been unconscionable at the time it was made, the court may refuse to enforce the contract or strike the unconscionable clause.",
            "VERIFIED_PRIMARY_STATUTE",
            "Uniform Commercial Code § 2-302"
        ));

        knowledgeBase.add(new LegalCitation(
            "United States",
            "Uniform Commercial Code",
            "UCC § 2-718",
            "Liquidation or Limitation of Damages; Penalties",
            "Damages for breach by either party may be liquidated in the agreement but only at an amount reasonable in light of anticipated or actual harm. A term fixing unreasonably large liquidated damages is void as a penalty.",
            "VERIFIED_PRIMARY_STATUTE",
            "Uniform Commercial Code § 2-718(1)"
        ));

        knowledgeBase.add(new LegalCitation(
            "United States",
            "California Business & Professions Code",
            "Section 16600",
            "Invalidity of Non-Compete Restraints",
            "Every contract by which anyone is restrained from engaging in a lawful profession, trade, or business of any kind is to that extent void. Non-compete covenants in employment are strictly void under California public policy.",
            "VERIFIED_PRIMARY_STATUTE",
            "Cal. Bus. & Prof. Code § 16600"
        ));

        knowledgeBase.add(new LegalCitation(
            "United States",
            "United States Copyright Act",
            "17 U.S.C. § 204(a)",
            "Execution of transfers of copyright ownership",
            "A transfer of copyright ownership (including exclusive licenses) is not valid unless an instrument of conveyance, or a note or memorandum of the transfer, is in writing and signed by the owner of the rights conveyed.",
            "VERIFIED_PRIMARY_STATUTE",
            "17 U.S. Code § 204(a)"
        ));

        knowledgeBase.add(new LegalCitation(
            "United States",
            "California Civil Code",
            "Section 3344",
            "Use of another's name, voice, signature, photograph, or likeness",
            "Any person who knowingly uses another's name, voice, signature, photograph, or likeness, in any manner, on or in products, merchandise, or goods, or for purposes of advertising or selling, without prior consent, is liable for statutory damages.",
            "VERIFIED_PRIMARY_STATUTE",
            "Cal. Civ. Code § 3344"
        ));

        knowledgeBase.add(new LegalCitation(
            "United States",
            "New York General Obligations Law",
            "Section 5-903",
            "Automatic renewal provisions of contracts for service",
            "Automatic renewal clauses for service, maintenance or repair contracts are unenforceable unless the person receiving the service is provided with advance written notice (15 to 30 days) calling attention to the renewal clause.",
            "VERIFIED_PRIMARY_STATUTE",
            "NY Gen. Oblig. Law § 5-903"
        ));

        // ================= UNITED KINGDOM =================
        knowledgeBase.add(new LegalCitation(
            "United Kingdom",
            "Consumer Rights Act 2015",
            "Section 62 & Schedule 2",
            "Requirement for contract terms and notices to be fair",
            "A term in a consumer contract is unfair if, contrary to the requirement of good faith, it causes a significant imbalance in the parties' rights and obligations under the contract to the detriment of the consumer. Schedule 2 lists terms that may be regarded as unfair.",
            "VERIFIED_PRIMARY_STATUTE",
            "Consumer Rights Act 2015, Part 2, Sec 62"
        ));

        knowledgeBase.add(new LegalCitation(
            "United Kingdom",
            "Unfair Contract Terms Act 1977",
            "Section 2 & Section 3",
            "Negligence liability and standard contractual terms",
            "A person cannot exclude or restrict his liability for death or personal injury resulting from negligence. For other loss or damage, exclusions must satisfy the statutory requirement of reasonableness.",
            "VERIFIED_PRIMARY_STATUTE",
            "Unfair Contract Terms Act 1977, c. 50"
        ));

        knowledgeBase.add(new LegalCitation(
            "United Kingdom",
            "Supreme Court Judgment",
            "Cavendish Square Holding BV v Makdessi [2015] UKSC 67",
            "Modern Test for Enforceable Liquidated Damages vs Penalties",
            "A contractual penalty clause is unenforceable if it imposes a detriment on the contract-breaker out of all proportion to any legitimate interest of the innocent party in the enforcement of the primary obligation.",
            "VERIFIED_PRECEDENT",
            "[2015] UKSC 67, [2016] AC 1172"
        ));

        knowledgeBase.add(new LegalCitation(
            "United Kingdom",
            "Copyright, Designs and Patents Act 1988",
            "Sections 77-80",
            "Moral Rights: Right to be identified as author & objection to derogatory treatment",
            "The author of a copyright work has the right to be identified as the author, and the right not to have the work subjected to derogatory treatment (distortion, mutilation or prejudicial modification).",
            "VERIFIED_PRIMARY_STATUTE",
            "CDPA 1988, c. 48, Part I, Ch. IV"
        ));

        // ================= EUROPEAN UNION =================
        knowledgeBase.add(new LegalCitation(
            "European Union",
            "General Data Protection Regulation",
            "Regulation (EU) 2016/679, Article 7",
            "Conditions for consent",
            "Consent must be demonstrable, clearly distinguishable from other matters, in an intelligible and easily accessible form using clear and plain language. The data subject has the right to withdraw consent at any time.",
            "VERIFIED_PRIMARY_STATUTE",
            "GDPR Regulation (EU) 2016/679, Art 7"
        ));

        knowledgeBase.add(new LegalCitation(
            "European Union",
            "Council Directive 93/13/EEC",
            "Article 3",
            "Unfair terms in consumer contracts",
            "A contractual term which has not been individually negotiated shall be regarded as unfair if, contrary to the requirement of good faith, it causes a significant imbalance in the parties' rights and obligations to the consumer's detriment.",
            "VERIFIED_PRIMARY_STATUTE",
            "Directive 93/13/EEC, Art 3"
        ));

        // ================= COMMON LAW / COMPARATIVE =================
        knowledgeBase.add(new LegalCitation(
            "Comparative / Common Law",
            "General Contract Law Doctrine",
            "Common Law Rule",
            "Doctrine of Contra Proferentem",
            "Ambiguity in an adhesion contract or standard-form agreement is construed against the party who prepared or drafted the contract.",
            "VERIFIED_PRECEDENT",
            "Standard Common Law Precedent"
        ));

        knowledgeBase.add(new LegalCitation(
            "Comparative / Common Law",
            "General Contract Law Doctrine",
            "Judicial Doctrine",
            "Rule Against Penalties",
            "Contractual damages provisions that serve solely as in terrorem punishments rather than genuine pre-estimates of loss or protection of legitimate interests are unenforceable.",
            "VERIFIED_PRECEDENT",
            "Dunlop Pneumatic Tyre Co Ltd v New Garage & Motor Co Ltd [1914] AC 79"
        ));
    }

    public List<LegalCitation> retrieveApplicableAuthorities(String detectedJurisdiction, String docText, List<String> detectedKeywords) {
        List<LegalCitation> matched = new ArrayList<>();
        String normalizedJurisdiction = normalizeJurisdiction(detectedJurisdiction);
        String lowerDoc = (docText != null) ? docText.toLowerCase(Locale.ROOT) : "";

        // First pass: add primary statutes for the confirmed or detected jurisdiction
        for (LegalCitation citation : knowledgeBase) {
            boolean jurisdictionMatch = citation.getJurisdiction().equalsIgnoreCase(normalizedJurisdiction)
                                     || ("United States".equalsIgnoreCase(normalizedJurisdiction) && citation.getJurisdiction().contains("United States"))
                                     || ("India".equalsIgnoreCase(normalizedJurisdiction) && citation.getJurisdiction().contains("India"))
                                     || ("United Kingdom".equalsIgnoreCase(normalizedJurisdiction) && citation.getJurisdiction().contains("United Kingdom"))
                                     || ("European Union".equalsIgnoreCase(normalizedJurisdiction) && citation.getJurisdiction().contains("European Union"));

            if (jurisdictionMatch) {
                // Check subject relevance
                if (isCitationRelevant(citation, lowerDoc, detectedKeywords)) {
                    matched.add(citation);
                }
            }
        }

        // If very few or no jurisdiction-specific citations found, add comparative common law principles
        if (matched.size() < 2) {
            for (LegalCitation citation : knowledgeBase) {
                if (citation.getJurisdiction().startsWith("Comparative") && !matched.contains(citation)) {
                    matched.add(citation);
                }
            }
        }

        // If no matches, return at least 2 relevant baseline citations
        if (matched.isEmpty()) {
            matched.add(knowledgeBase.get(knowledgeBase.size() - 2));
            matched.add(knowledgeBase.get(knowledgeBase.size() - 1));
        }

        return matched;
    }

    private boolean isCitationRelevant(LegalCitation citation, String lowerDoc, List<String> keywords) {
        String sec = citation.getSection().toLowerCase(Locale.ROOT);
        String title = citation.getAuthorityTitle().toLowerCase(Locale.ROOT);
        String princ = citation.getPrinciple().toLowerCase(Locale.ROOT);

        // Keyword checks
        if (keywords != null) {
            for (String kw : keywords) {
                String k = kw.toLowerCase(Locale.ROOT);
                if (title.contains(k) || princ.contains(k) || sec.contains(k)) return true;
            }
        }

        if (lowerDoc.contains("penalty") || lowerDoc.contains("liquidated damage") || lowerDoc.contains("late fee")) {
            if (princ.contains("penalty") || princ.contains("liquidated damages")) return true;
        }
        if (lowerDoc.contains("non-compete") || lowerDoc.contains("restraint of trade") || lowerDoc.contains("employment")) {
            if (princ.contains("restraint of trade") || princ.contains("non-compete")) return true;
        }
        if (lowerDoc.contains("copyright") || lowerDoc.contains("photograph") || lowerDoc.contains("likeness") || lowerDoc.contains("licen")) {
            if (citation.getStatute().contains("Copyright") || princ.contains("likeness") || princ.contains("photo") || princ.contains("moral rights")) return true;
        }
        if (lowerDoc.contains("lease") || lowerDoc.contains("rent") || lowerDoc.contains("evict") || lowerDoc.contains("deposit")) {
            if (citation.getStatute().contains("Transfer of Property") || princ.contains("lease") || princ.contains("consumer")) return true;
        }
        if (lowerDoc.contains("privacy") || lowerDoc.contains("personal data") || lowerDoc.contains("consent")) {
            if (citation.getStatute().contains("Data Protection") || citation.getStatute().contains("GDPR") || princ.contains("consent")) return true;
        }
        if (lowerDoc.contains("consumer") || lowerDoc.contains("unfair term") || lowerDoc.contains("unilateral")) {
            if (princ.contains("unfair") || princ.contains("unconscionable")) return true;
        }

        return false;
    }

    public String detectJurisdictionFromText(String docText) {
        if (docText == null || docText.trim().isEmpty()) return "Undetermined / General Common Law";
        String lower = docText.toLowerCase(Locale.ROOT);

        // Specific Governing Law / Jurisdiction phrases
        if (lower.contains("laws of india") || lower.contains("courts in new delhi") || lower.contains("courts of mumbai") || 
            lower.contains("courts at bangalore") || lower.contains("indian law") || lower.contains("jurisdiction of india") ||
            lower.contains("laws of the republic of india") || lower.contains("delhi high court")) {
            return "India";
        }
        if (lower.contains("laws of california") || lower.contains("state of california") || lower.contains("courts of california")) {
            return "United States (California)";
        }
        if (lower.contains("laws of new york") || lower.contains("state of new york") || lower.contains("courts of new york")) {
            return "United States (New York)";
        }
        if (lower.contains("laws of delaware") || lower.contains("state of delaware")) {
            return "United States (Delaware)";
        }
        if (lower.contains("laws of the united states") || lower.contains("laws of the state of") || lower.contains("federal courts of the united states")) {
            return "United States";
        }
        if (lower.contains("laws of england and wales") || lower.contains("courts of england") || lower.contains("english law") || lower.contains("laws of the united kingdom")) {
            return "United Kingdom";
        }
        if (lower.contains("laws of germany") || lower.contains("laws of france") || lower.contains("european union law") || lower.contains("gdpr")) {
            return "European Union";
        }
        if (lower.contains("laws of canada") || lower.contains("province of ontario") || lower.contains("province of british columbia")) {
            return "Canada";
        }
        if (lower.contains("laws of australia") || lower.contains("state of new south wales") || lower.contains("state of victoria")) {
            return "Australia";
        }

        // Geographical hints
        if (lower.contains("pin code") || lower.contains("aadhaar") || lower.contains("pan card") || lower.contains("rupees") || lower.contains("rs.") || lower.contains("₹")) {
            return "India";
        }
        if (lower.contains("zip code") || lower.contains("ssn") || lower.contains("irs") || lower.contains("delaware llc") || lower.contains("california corporation")) {
            return "United States";
        }

        return "Undetermined / General Common Law";
    }

    public String normalizeJurisdiction(String input) {
        if (input == null || input.trim().isEmpty()) return "Comparative / Common Law";
        String lower = input.toLowerCase(Locale.ROOT);
        if (lower.contains("india")) return "India";
        if (lower.contains("california") || lower.contains("new york") || lower.contains("delaware") || lower.contains("united states") || lower.contains("usa") || lower.contains("u.s.")) return "United States";
        if (lower.contains("england") || lower.contains("wales") || lower.contains("uk") || lower.contains("united kingdom") || lower.contains("britain")) return "United Kingdom";
        if (lower.contains("european union") || lower.contains("eu") || lower.contains("gdpr")) return "European Union";
        if (lower.contains("canada")) return "Canada";
        if (lower.contains("australia")) return "Australia";
        return "Comparative / Common Law";
    }

    public List<LegalCitation> getAllKnowledge() {
        return Collections.unmodifiableList(knowledgeBase);
    }
}
