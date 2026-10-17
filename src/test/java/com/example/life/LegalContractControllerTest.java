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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class LegalContractControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepo;

    private User testUser;
    private MockHttpSession session;

    @BeforeEach
    public void setup() {
        testUser = userRepo.findByEmail("legal_test@example.com");
        if (testUser == null) {
            testUser = new User();
            testUser.setEmail("legal_test@example.com");
            testUser.setFirstName("Legal");
            testUser.setLastName("Tester");
            testUser.setRole("ROLE_USER");
            testUser.setSubscriptionTier(SubscriptionTier.PRO_COMMANDER);
            testUser.setActive(true);
            testUser.setPassword("Password123!");
            userRepo.save(testUser);
        }

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(
                new UsernamePasswordAuthenticationToken(testUser.getEmail(), "Password123!",
                        Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER")))
        );

        session = new MockHttpSession();
        session.setAttribute("SPRING_SECURITY_CONTEXT", securityContext);
        session.setAttribute("loggedInUser", testUser);
    }

    @Test
    @DisplayName("POST /api/legal/analyze without authentication is redirected to login")
    public void testAnalyzeUnauthorized() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "contract.txt", "text/plain", "Sample contract text".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/legal/analyze").file(file))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @DisplayName("POST /api/legal/analyze with unresolvable user returns 403 Forbidden")
    public void testAnalyzeMissingSessionUser() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "contract.txt", "text/plain", "Sample contract text".getBytes(StandardCharsets.UTF_8));
        MockHttpSession unknownUserSession = new MockHttpSession();
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(
                new UsernamePasswordAuthenticationToken("unknown_nonexistent_user@example.com", "Password123!",
                        Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER")))
        );
        unknownUserSession.setAttribute("SPRING_SECURITY_CONTEXT", securityContext);

        mockMvc.perform(multipart("/api/legal/analyze")
                        .file(file)
                        .session(unknownUserSession))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("POST /api/legal/analyze with authenticated user succeeds and caches active analysis")
    public void testAnalyzeAuthorized() throws Exception {
        String agreement = "RESIDENTIAL LEASE AGREEMENT\n"
                + "Between Landlord Properties and Tenant Jane.\n"
                + "Clause 1. Rent shall increase by 50% without notice.\n"
                + "Clause 2. Penalty of $10,000 for any minor delay.\n"
                + "Governed by the laws of India.\n";

        MockMultipartFile file = new MockMultipartFile("file", "lease.txt", "text/plain", agreement.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/legal/analyze")
                        .file(file)
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.documentType").exists())
                .andExpect(jsonPath("$.riskLevel").exists())
                .andExpect(jsonPath("$.detectedIssues").isArray())
                .andExpect(jsonPath("$.draftedCorrectionLetter").isNotEmpty());
    }

    @Test
    @DisplayName("POST /api/legal/letter/generate creates customized defense letter")
    public void testGenerateDefenseLetterEndpoint() throws Exception {
        // Pre-audit document to seed session
        String agreement = "EMPLOYMENT CONTRACT\nBetween Employer Inc and Employee Bob.\nClause 5. Non-compete for 5 years.\nGoverned by the laws of California.\n";
        MockMultipartFile file = new MockMultipartFile("file", "emp.txt", "text/plain", agreement.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/legal/analyze")
                        .file(file)
                        .session(session))
                .andExpect(status().isOk());

        String jsonPayload = "{"
                + "\"letterType\": \"FORMAL_OBJECTION\","
                + "\"tone\": \"FIRM\","
                + "\"senderName\": \"Bob Employee\","
                + "\"recipientName\": \"Employer Legal Team\""
                + "}";

        mockMvc.perform(post("/api/legal/letter/generate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonPayload)
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.letter").isNotEmpty());
    }

    @Test
    @DisplayName("POST /api/legal/chat answers contract questions")
    public void testLegalChatEndpoint() throws Exception {
        String agreement = "SERVICE AGREEMENT\nBetween Agency and Freelancer.\nClause 3. Photographer gives irrevocable, perpetual license to their likeness and photos.\n";
        MockMultipartFile file = new MockMultipartFile("file", "service.txt", "text/plain", agreement.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/legal/analyze")
                        .file(file)
                        .session(session))
                .andExpect(status().isOk());

        String chatPayload = "{"
                + "\"message\": \"Can they use my photo commercially?\","
                + "\"history\": []"
                + "}";

        mockMvc.perform(post("/api/legal/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(chatPayload)
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.reply").isNotEmpty());
    }
}
