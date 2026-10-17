package com.example.life;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class LegalContractLibraryTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private LegalContractRepository legalContractRepo;

    @Autowired
    private LegalContractService legalContractService;

    private User userA;
    private User userB;
    private MockHttpSession sessionA;
    private MockHttpSession sessionB;

    @BeforeEach
    public void setup() {
        // Setup User A
        userA = userRepo.findByEmail("lib_user_a@example.com");
        if (userA == null) {
            userA = new User();
            userA.setEmail("lib_user_a@example.com");
            userA.setFirstName("Alice");
            userA.setLastName("Advocate");
            userA.setRole("ROLE_USER");
            userA.setSubscriptionTier(SubscriptionTier.PRO_COMMANDER);
            userA.setActive(true);
            userA.setPassword("Password123!");
            userRepo.save(userA);
        }

        // Setup User B
        userB = userRepo.findByEmail("lib_user_b@example.com");
        if (userB == null) {
            userB = new User();
            userB.setEmail("lib_user_b@example.com");
            userB.setFirstName("Bob");
            userB.setLastName("Barrister");
            userB.setRole("ROLE_USER");
            userB.setSubscriptionTier(SubscriptionTier.PRO_COMMANDER);
            userB.setActive(true);
            userB.setPassword("Password123!");
            userRepo.save(userB);
        }

        // Setup Session A
        SecurityContext secA = SecurityContextHolder.createEmptyContext();
        secA.setAuthentication(new UsernamePasswordAuthenticationToken(userA.getEmail(), "Password123!",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))));
        sessionA = new MockHttpSession();
        sessionA.setAttribute("SPRING_SECURITY_CONTEXT", secA);
        sessionA.setAttribute("loggedInUser", userA);

        // Setup Session B
        SecurityContext secB = SecurityContextHolder.createEmptyContext();
        secB.setAuthentication(new UsernamePasswordAuthenticationToken(userB.getEmail(), "Password123!",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))));
        sessionB = new MockHttpSession();
        sessionB.setAttribute("SPRING_SECURITY_CONTEXT", secB);
        sessionB.setAttribute("loggedInUser", userB);

        // Clean slate for test isolation
        legalContractRepo.deleteAll(legalContractRepo.findByUserIdOrderByUploadTimeDesc(userA.getId()));
        legalContractRepo.deleteAll(legalContractRepo.findByUserIdOrderByUploadTimeDesc(userB.getId()));
    }

    @Test
    @DisplayName("Test A — Existing analyze contract workflow continues working and persists contract")
    public void testExistingAnalyzeWorkflowAndPersistence() throws Exception {
        String contractText = "RESIDENTIAL LEASE AGREEMENT\n"
                + "Between Landlord Corp and Tenant Alice.\n"
                + "Clause 1. Rent is $2,500 due on 1st of every month.\n"
                + "Clause 2. Penalty of $500 for any late payment.\n"
                + "Governed by the laws of India.\n";

        MockMultipartFile file = new MockMultipartFile("file", "alice_lease.txt", "text/plain",
                contractText.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/legal/analyze")
                        .file(file)
                        .session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").isNotEmpty())
                .andExpect(jsonPath("$.documentType").exists())
                .andExpect(jsonPath("$.riskLevel").exists())
                .andExpect(jsonPath("$.detectedIssues").isArray());

        // Verify it was persistently saved to database for userA
        List<LegalContract> contracts = legalContractRepo.findByUserIdOrderByUploadTimeDesc(userA.getId());
        assertFalse(contracts.isEmpty(), "User A should have at least 1 persisted contract");
        LegalContract latest = contracts.get(0);
        assertNotNull(latest.getExtractedText(), "Extracted text must be saved");
        assertTrue(latest.getExtractedText().contains("RESIDENTIAL LEASE"), "Stored text must contain contract keywords");
    }

    @Test
    @DisplayName("Test B — GET /api/legal/contracts lists persistent contracts with metadata")
    public void testListUserContracts() throws Exception {
        // Pre-audit contract
        String text = "NON-DISCLOSURE AGREEMENT\nBetween Alpha Tech and Alice.\nClause 1. Confidentiality obligations last 5 years.\n";
        MockMultipartFile file = new MockMultipartFile("file", "nda_alpha.txt", "text/plain",
                text.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/legal/analyze").file(file).session(sessionA))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/legal/contracts").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", isA(List.class)))
                .andExpect(jsonPath("$[0].title").isNotEmpty())
                .andExpect(jsonPath("$[0].documentType").isNotEmpty())
                .andExpect(jsonPath("$[0].riskLevel").isNotEmpty())
                .andExpect(jsonPath("$[0].uploadTimeFormatted").isNotEmpty())
                .andExpect(jsonPath("$[0].category").value("NDA"))
                .andExpect(jsonPath("$[0].categoryDisplayName").value("NDA / Non-Disclosure Agreement"))
                .andExpect(jsonPath("$[0].uploadTimestamp").isNumber())
                .andExpect(jsonPath("$[0].uploadDateIso").isNotEmpty());
    }

    @Test
    @DisplayName("Test D — GET /api/legal/contracts/{id} returns details and extracted text")
    public void testGetContractDetails() throws Exception {
        String text = "EMPLOYMENT CONTRACT\nBetween Enterprise Co and Alice.\nClause 3. Non-solicitation of clients for 24 months.\n";
        MockMultipartFile file = new MockMultipartFile("file", "employment.txt", "text/plain",
                text.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/legal/analyze").file(file).session(sessionA))
                .andExpect(status().isOk());

        List<LegalContract> contracts = legalContractRepo.findByUserIdOrderByUploadTimeDesc(userA.getId());
        Long contractId = contracts.get(0).getId();

        mockMvc.perform(get("/api/legal/contracts/" + contractId).session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contract.id").value(contractId))
                .andExpect(jsonPath("$.extractedText").value(containsString("EMPLOYMENT CONTRACT")))
                .andExpect(jsonPath("$.documentProfile").exists());
    }

    @Test
    @DisplayName("Test E — Document-aware chat context activation and follow-up")
    public void testDocumentAwareChatContext() throws Exception {
        String text = "SPECIAL VENDOR AGREEMENT\nBetween TechCorp and Alice.\nClause 9. Refund policy guarantees 100% money back within 45 days.\n";
        MockMultipartFile file = new MockMultipartFile("file", "vendor_terms.txt", "text/plain",
                text.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/legal/analyze").file(file).session(sessionA))
                .andExpect(status().isOk());

        List<LegalContract> contracts = legalContractRepo.findByUserIdOrderByUploadTimeDesc(userA.getId());
        Long contractId = contracts.get(0).getId();

        // 1. Activate contract in session
        mockMvc.perform(post("/api/legal/contracts/" + contractId + "/activate").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentId").value(contractId.toString()));

        // 2. Chat with documentId
        String chatPayload = "{"
                + "\"documentId\": \"" + contractId + "\","
                + "\"message\": \"What is the highest risk in this agreement?\","
                + "\"history\": []"
                + "}";

        mockMvc.perform(post("/api/legal/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(chatPayload)
                        .session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.reply").isNotEmpty());
    }

    @Test
    @DisplayName("Test F — Multi-contract batch summary with cross-document overview")
    public void testBatchContractSummary() throws Exception {
        // Upload Contract 1
        String text1 = "AGREEMENT ONE\nBetween Acme and Alice.\nClause 1. Payment due in 30 days.\n";
        MockMultipartFile file1 = new MockMultipartFile("file", "doc1.txt", "text/plain", text1.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/legal/analyze").file(file1).session(sessionA)).andExpect(status().isOk());

        // Upload Contract 2
        String text2 = "AGREEMENT TWO\nBetween Beta and Alice.\nClause 1. Payment due in 60 days.\n";
        MockMultipartFile file2 = new MockMultipartFile("file", "doc2.txt", "text/plain", text2.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/legal/analyze").file(file2).session(sessionA)).andExpect(status().isOk());

        List<LegalContract> contracts = legalContractRepo.findByUserIdOrderByUploadTimeDesc(userA.getId());
        assertTrue(contracts.size() >= 2);
        Long id1 = contracts.get(0).getId();
        Long id2 = contracts.get(1).getId();

        String payload = "{\"contractIds\": [" + id1 + ", " + id2 + "], \"all\": false}";

        mockMvc.perform(post("/api/legal/contracts/batch-summary")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.summary").value(containsString("CONSOLIDATED CONTRACT PORTFOLIO SUMMARY")))
                .andExpect(jsonPath("$.summary").value(containsString("PART 1: INDIVIDUAL DOCUMENT ASSESSMENTS")))
                .andExpect(jsonPath("$.summary").value(containsString("PART 2: CONSOLIDATED CROSS-DOCUMENT OVERVIEW")));
    }

    @Test
    @DisplayName("Test G — Strict Per-User Data Isolation: User B CANNOT access User A's contracts (IDOR Defense)")
    public void testStrictUserIsolationAndIdorPrevention() throws Exception {
        // User A uploads confidential agreement
        String textA = "CONFIDENTIAL PATENT ASSIGNMENT\nProprietary text belonging strictly to Alice.\n";
        MockMultipartFile fileA = new MockMultipartFile("file", "patent_a.txt", "text/plain", textA.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/legal/analyze").file(fileA).session(sessionA)).andExpect(status().isOk());

        List<LegalContract> contractsA = legalContractRepo.findByUserIdOrderByUploadTimeDesc(userA.getId());
        Long idA = contractsA.get(0).getId();

        // 1. User B attempts GET /api/legal/contracts/{idA} -> Expect 404 Not Found
        mockMvc.perform(get("/api/legal/contracts/" + idA).session(sessionB))
                .andExpect(status().isNotFound());

        // 2. User B attempts preview /api/legal/contracts/{idA}/preview -> Expect 404
        mockMvc.perform(get("/api/legal/contracts/" + idA + "/preview").session(sessionB))
                .andExpect(status().isNotFound());

        // 3. User B attempts download /api/legal/contracts/{idA}/download -> Expect 404
        mockMvc.perform(get("/api/legal/contracts/" + idA + "/download").session(sessionB))
                .andExpect(status().isNotFound());

        // 4. User B attempts activate /api/legal/contracts/{idA}/activate -> Expect 404
        mockMvc.perform(post("/api/legal/contracts/" + idA + "/activate").session(sessionB))
                .andExpect(status().isNotFound());

        // 5. User B attempts delete /api/legal/contracts/{idA} -> Expect 404
        mockMvc.perform(delete("/api/legal/contracts/" + idA).session(sessionB))
                .andExpect(status().isNotFound());

        // 6. User B attempts batch summary including User A's contract idA -> idA must not be leaked
        String payload = "{\"contractIds\": [" + idA + "], \"all\": false}";
        mockMvc.perform(post("/api/legal/contracts/batch-summary")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .session(sessionB))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.summary").value(containsString("No eligible contracts found in your persistent library.")));

        // 7. User B attempts chat using User A's documentId -> Expect 400 Bad Request
        String chatPayload = "{\"documentId\": \"" + idA + "\", \"message\": \"What does this contract say?\"}";
        mockMvc.perform(post("/api/legal/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(chatPayload)
                        .session(sessionB))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Test H — Empty states and unauthenticated access restrictions")
    public void testEmptyStatesAndUnauthenticatedAccess() throws Exception {
        // Unauthenticated request to contract library returns 403
        mockMvc.perform(get("/api/legal/contracts"))
                .andExpect(status().is3xxRedirection()); // redirects to login or 403

        // Non-existent contract ID returns 404
        mockMvc.perform(get("/api/legal/contracts/999999999").session(sessionA))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Test I — Single contract immediate summarization endpoint")
    public void testSingleContractSummarization() throws Exception {
        String text = "INDEPENDENT CONTRACTOR AGREEMENT\nBetween Agency Co and Alice.\nClause 1. Consulting services delivered over 6 months.\n";
        MockMultipartFile file = new MockMultipartFile("file", "contractor_agreement.txt", "text/plain",
                text.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/legal/analyze").file(file).session(sessionA))
                .andExpect(status().isOk());

        List<LegalContract> contracts = legalContractRepo.findByUserIdOrderByUploadTimeDesc(userA.getId());
        Long contractId = contracts.get(0).getId();

        mockMvc.perform(post("/api/legal/contracts/" + contractId + "/summary").session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.contractId").value(contractId))
                .andExpect(jsonPath("$.summary").isNotEmpty());
    }

    @Test
    @DisplayName("Test J — Summarize all contracts (all: true) without checkbox selection")
    public void testSummarizeAllContracts() throws Exception {
        String payload = "{\"all\": true}";
        mockMvc.perform(post("/api/legal/contracts/batch-summary")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload)
                        .session(sessionA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.all").value(true))
                .andExpect(jsonPath("$.summary").isNotEmpty());
    }
}
