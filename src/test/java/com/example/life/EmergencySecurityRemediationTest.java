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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class EmergencySecurityRemediationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private IdentityCardRepository identityCardRepository;

    @Autowired
    private CredentialRepository credentialRepository;

    @Autowired
    private SubscriptionRepository subscriptionRepository;

    @Autowired
    private PhysicalAssetRepository physicalAssetRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User freeUser;
    private MockHttpSession freeSession;

    private User commanderUser;
    private MockHttpSession commanderSession;

    @BeforeEach
    public void setUp() {
        // Free user with expired trial
        String freeEmail = "security_free_user@example.com";
        freeUser = userRepository.findByEmail(freeEmail);
        if (freeUser == null) {
            freeUser = new User();
            freeUser.setEmail(freeEmail);
            freeUser.setName("Free Security Tester");
            freeUser.setPassword(passwordEncoder.encode("Password123!"));
            freeUser.setRole("ROLE_USER");
            freeUser.setActive(true);
            freeUser.setSubscriptionTier(SubscriptionTier.FREE_OPERATOR);
            freeUser.setTrialExpirationDate(LocalDateTime.now().minusDays(1)); // Expired trial
            freeUser = userRepository.save(freeUser);
        } else {
            freeUser.setSubscriptionTier(SubscriptionTier.FREE_OPERATOR);
            freeUser.setTrialExpirationDate(LocalDateTime.now().minusDays(1));
            freeUser = userRepository.save(freeUser);
        }

        SecurityContext secFree = SecurityContextHolder.createEmptyContext();
        secFree.setAuthentication(new UsernamePasswordAuthenticationToken(freeUser.getEmail(), "Password123!",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))));
        freeSession = new MockHttpSession();
        freeSession.setAttribute("SPRING_SECURITY_CONTEXT", secFree);
        freeSession.setAttribute("loggedInUser", freeUser);

        // Commander user
        String cmdEmail = "security_commander_user@example.com";
        commanderUser = userRepository.findByEmail(cmdEmail);
        if (commanderUser == null) {
            commanderUser = new User();
            commanderUser.setEmail(cmdEmail);
            commanderUser.setName("Commander Security Tester");
            commanderUser.setPassword(passwordEncoder.encode("Password123!"));
            commanderUser.setRole("ROLE_USER");
            commanderUser.setActive(true);
            commanderUser.setSubscriptionTier(SubscriptionTier.COMMANDER);
            commanderUser = userRepository.save(commanderUser);
        } else {
            commanderUser.setSubscriptionTier(SubscriptionTier.COMMANDER);
            commanderUser = userRepository.save(commanderUser);
        }

        SecurityContext secCmd = SecurityContextHolder.createEmptyContext();
        secCmd.setAuthentication(new UsernamePasswordAuthenticationToken(commanderUser.getEmail(), "Password123!",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))));
        commanderSession = new MockHttpSession();
        commanderSession.setAttribute("SPRING_SECURITY_CONTEXT", secCmd);
        commanderSession.setAttribute("loggedInUser", commanderUser);
    }

    // =========================================================================
    // 1. PRIVATE FILE ACCESS HARDENING (Phase C)
    // =========================================================================

    @Test
    @DisplayName("Verify unauthenticated access to vault download endpoint is denied or redirected")
    public void testUnauthenticatedVaultDownloadDenied() throws Exception {
        mockMvc.perform(get("/api/vault/download/secret_document.pdf"))
                .andExpect(result -> {
                    int status = result.getResponse().getStatus();
                    assertTrue(status == 401 || status == 403 || status == 302 || status == 404,
                            "Unauthenticated access must not return HTTP 200 OK. Actual status: " + status);
                });
    }

    @Test
    @DisplayName("Verify direct static access to vault uploads directory is not exposed")
    public void testStaticVaultUploadsNotAccessible() throws Exception {
        mockMvc.perform(get("/uploads/vault/secret_document.pdf"))
                .andExpect(result -> {
                    int status = result.getResponse().getStatus();
                    assertNotEquals(200, status, "Static vault files must not be directly publicly accessible");
                });
    }

    // =========================================================================
    // 2. UNAUTHENTICATED AI ENDPOINTS CONTAINMENT (Phase G)
    // =========================================================================

    @Test
    @DisplayName("Verify unauthenticated /api/nexus/realtime/session is blocked (401 or redirect to login)")
    public void testUnauthenticatedRealtimeSessionBlocked() throws Exception {
        mockMvc.perform(post("/api/nexus/realtime/session"))
                .andExpect(result -> {
                    int status = result.getResponse().getStatus();
                    assertTrue(status == 401 || status == 302, "Must be blocked with 401 or 302 redirect. Actual: " + status);
                });
    }

    @Test
    @DisplayName("Verify unauthenticated /api/nexus/vision is blocked (401 or redirect to login)")
    public void testUnauthenticatedVisionBlocked() throws Exception {
        mockMvc.perform(post("/api/nexus/vision")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"Describe this image\",\"image\":\"base64data\"}"))
                .andExpect(result -> {
                    int status = result.getResponse().getStatus();
                    assertTrue(status == 401 || status == 302, "Must be blocked with 401 or 302 redirect. Actual: " + status);
                });
    }

    @Test
    @DisplayName("Verify unauthenticated /api/nexus/imagine is blocked (401 or redirect to login)")
    public void testUnauthenticatedImagineBlocked() throws Exception {
        mockMvc.perform(post("/api/nexus/imagine")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"A cybersecurity shield\"}"))
                .andExpect(result -> {
                    int status = result.getResponse().getStatus();
                    assertTrue(status == 401 || status == 302, "Must be blocked with 401 or 302 redirect. Actual: " + status);
                });
    }

    @Test
    @DisplayName("Verify unauthenticated /api/nexus/voice is blocked (401 or redirect to login)")
    public void testUnauthenticatedVoiceBlocked() throws Exception {
        MockMultipartFile audioFile = new MockMultipartFile("audio", "sample.webm", "audio/webm", new byte[]{0x1A, 0x45, (byte) 0xDF, (byte) 0xA3});
        mockMvc.perform(multipart("/api/nexus/voice").file(audioFile))
                .andExpect(result -> {
                    int status = result.getResponse().getStatus();
                    assertTrue(status == 401 || status == 302, "Must be blocked with 401 or 302 redirect. Actual: " + status);
                });
    }

    // =========================================================================
    // 3. AI ENDPOINT TIER RESTRICTIONS (Phase G)
    // =========================================================================

    @Test
    @DisplayName("Verify free tier user with expired trial calling /api/nexus/imagine receives 403 UPGRADE_REQUIRED")
    public void testFreeTierBlockedFromImagine() throws Exception {
        mockMvc.perform(post("/api/nexus/imagine")
                .session(freeSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"A cybersecurity shield\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.message").value(containsString("Pro Commander")));
    }

    @Test
    @DisplayName("Verify free tier user with expired trial calling /api/nexus/vision receives 403 UPGRADE_REQUIRED")
    public void testFreeTierBlockedFromVision() throws Exception {
        mockMvc.perform(post("/api/nexus/vision")
                .session(freeSession)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"prompt\":\"Analyze\",\"image\":\"data\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"));
    }

    // =========================================================================
    // 4. PAYMENT INTEGRITY & PRICING VERIFICATION (Phase F)
    // =========================================================================

    @Test
    @DisplayName("Verify /api/checkout/create-order rejects tampered amounts (e.g. amount=1)")
    public void testTamperedPaymentAmountRejected() throws Exception {
        mockMvc.perform(post("/api/checkout/create-order")
                .session(commanderSession)
                .param("amount", "1")
                .param("tier", "COMMANDER"))
                .andExpect(result -> {
                    String content = result.getResponse().getContentAsString();
                    assertFalse(content.contains("\"amount\":100,"), "Server must not use tampered amount=1 (100 paise)");
                });
    }

    @Test
    @DisplayName("Verify /api/checkout/create-order rejects arbitrary invalid plan prices with 400 Bad Request")
    public void testArbitraryAmountWithoutValidTierRejected() throws Exception {
        mockMvc.perform(post("/api/checkout/create-order")
                .session(freeSession)
                .param("amount", "42"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").exists());
    }

    // =========================================================================
    // 5. ANTI-ENUMERATION ON PASSWORD RESET (Phase E)
    // =========================================================================

    @Test
    @DisplayName("Verify /api/auth/request-reset returns uniform generic confirmation for non-existent users")
    public void testRequestResetAntiEnumeration() throws Exception {
        mockMvc.perform(post("/api/auth/request-reset")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"non_existent_ghost_operator_999@example.com\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value(containsString("If an account with this email exists")));
    }

    // =========================================================================
    // 6. STATE-CHANGING REQUEST & CSRF CONTAINMENT (Phase D)
    // =========================================================================

    @Test
    @DisplayName("Verify destructive GET /deleteDoc/{id} redirects safely WITHOUT deleting the document")
    public void testGetDeleteDocDoesNotDelete() throws Exception {
        Document doc = new Document();
        doc.setFileName("critical_classified_file.pdf");
        doc.setUser(commanderUser);
        doc.setUploadTime(LocalDateTime.now());
        doc = documentRepository.save(doc);
        Long docId = doc.getId();

        // Perform GET request
        mockMvc.perform(get("/deleteDoc/" + docId)
                .session(commanderSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital"));

        // Document MUST STILL EXIST in the database
        assertTrue(documentRepository.findById(docId).isPresent(),
                "Destructive action must not execute via HTTP GET");

        // Clean up via POST
        mockMvc.perform(post("/deleteDoc/" + docId)
                .session(commanderSession))
                .andExpect(status().is3xxRedirection());

        assertFalse(documentRepository.findById(docId).isPresent(),
                "Authorized POST request must perform deletion");
    }

    @Test
    @DisplayName("Verify destructive GET /deleteCard/{id} redirects safely WITHOUT deleting identity card")
    public void testGetDeleteCardDoesNotDelete() throws Exception {
        IdentityCard card = new IdentityCard();
        card.setCardName("PASSPORT");
        card.setCardHolder("JANE DOE");
        card.setCardNumber("Z12345678");
        card.setUser(commanderUser);
        card = identityCardRepository.save(card);
        Long cardId = card.getId();

        mockMvc.perform(get("/deleteCard/" + cardId)
                .session(commanderSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/identity"));

        assertTrue(identityCardRepository.findById(cardId).isPresent(),
                "Card must not be deleted via GET");

        // Delete via POST
        mockMvc.perform(post("/deleteCard/" + cardId)
                .session(commanderSession))
                .andExpect(status().is3xxRedirection());

        assertFalse(identityCardRepository.findById(cardId).isPresent());
    }

    @Test
    @DisplayName("Verify destructive GET /deleteSecret/{id} redirects safely WITHOUT deleting credential")
    public void testGetDeleteSecretDoesNotDelete() throws Exception {
        Credential cred = new Credential();
        cred.setTitle("AWS Root Secret");
        cred.setSecretValue("super_secret_key");
        cred.setCategory("API");
        cred.setUser(commanderUser);
        cred = credentialRepository.save(cred);
        Long credId = cred.getId();

        mockMvc.perform(get("/deleteSecret/" + credId)
                .session(commanderSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/secrets"));

        assertTrue(credentialRepository.findById(credId).isPresent(),
                "Credential must not be deleted via GET");

        // Delete via POST
        mockMvc.perform(post("/deleteSecret/" + credId)
                .session(commanderSession))
                .andExpect(status().is3xxRedirection());

        assertFalse(credentialRepository.findById(credId).isPresent());
    }
}
