package com.example.life;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
public class EnterpriseSecurityHardeningTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private SubscriptionRepository subRepo;

    @Autowired
    private PhysicalAssetRepository assetRepo;

    @Autowired
    private IdentityCardRepository cardRepo;

    @Autowired
    private CredentialRepository credRepo;

    @Autowired
    private DocumentRepository docRepo;

    @Autowired
    private DocumentService docService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private RateLimitingService rateLimitingService;

    private User userA;
    private User userB;

    @BeforeEach
    public void setup() {
        // Prepare User A
        userA = userRepo.findByEmail("user_alpha@example.com");
        if (userA == null) {
            userA = new User();
            userA.setEmail("user_alpha@example.com");
            userA.setFirstName("Alpha");
            userA.setLastName("User");
            userA.setRole("ROLE_USER");
            userA.setActive(true);
            userA.setPassword(passwordEncoder.encode("PassAlpha123!"));
            userA = userRepo.save(userA);
        }

        // Prepare User B
        userB = userRepo.findByEmail("user_beta@example.com");
        if (userB == null) {
            userB = new User();
            userB.setEmail("user_beta@example.com");
            userB.setFirstName("Beta");
            userB.setLastName("User");
            userB.setRole("ROLE_USER");
            userB.setActive(true);
            userB.setPassword(passwordEncoder.encode("PassBeta123!"));
            userB = userRepo.save(userB);
        }
    }

    @Test
    @DisplayName("IDOR Defense: User B cannot delete User A's subscription")
    public void testCrossUserSubscriptionIdorBlocked() throws Exception {
        Subscription subA = new Subscription();
        subA.setServiceName("Alpha_AWS_Cloud");
        subA.setCost(150.0);
        subA.setCycle("Monthly");
        subA.setNextBillingDate(LocalDate.now().plusMonths(1));
        subA.setUser(userA);
        subA = subRepo.save(subA);

        MockHttpSession sessionB = new MockHttpSession();
        sessionB.setAttribute("loggedInUser", userB);
        sessionB.setAttribute("vault_unlocked", true);

        mockMvc.perform(get("/deleteSub/" + subA.getId()).session(sessionB))
                .andExpect(status().is3xxRedirection());

        // Verify subA was NOT deleted
        assertTrue(subRepo.findById(subA.getId()).isPresent(), "User A's subscription must remain protected from User B");

        // Clean up
        subRepo.delete(subA);
    }

    @Test
    @DisplayName("IDOR Defense: User B cannot delete User A's physical asset")
    public void testCrossUserPhysicalAssetIdorBlocked() throws Exception {
        PhysicalAsset assetA = new PhysicalAsset();
        assetA.setName("Alpha_MacBook_Pro");
        assetA.setCategory("ELECTRONICS");
        assetA.setSerialNumber("SN-ALPHA-999");
        assetA.setPurchasePrice(2499.0);
        assetA.setPurchaseDate(LocalDate.now().minusMonths(6));
        assetA.setUser(userA);
        assetA = assetRepo.save(assetA);

        MockHttpSession sessionB = new MockHttpSession();
        sessionB.setAttribute("loggedInUser", userB);
        sessionB.setAttribute("vault_unlocked", true);

        mockMvc.perform(get("/deleteAsset/" + assetA.getId()).session(sessionB))
                .andExpect(status().is3xxRedirection());

        // Verify assetA was NOT deleted
        assertTrue(assetRepo.findById(assetA.getId()).isPresent(), "User A's asset must remain protected from User B");

        // Clean up
        assetRepo.delete(assetA);
    }

    @Test
    @DisplayName("IDOR Defense: User B cannot delete User A's identity card")
    public void testCrossUserIdentityCardIdorBlocked() throws Exception {
        IdentityCard cardA = new IdentityCard();
        cardA.setCardName("Alpha_Passport");
        cardA.setCardHolder("Alpha User");
        cardA.setCardNumber("PASS-ALPHA-777");
        cardA.setExpiryDate("2032-05-15");
        cardA.setUser(userA);
        cardA = cardRepo.save(cardA);

        MockHttpSession sessionB = new MockHttpSession();
        sessionB.setAttribute("loggedInUser", userB);
        sessionB.setAttribute("vault_unlocked", true);

        mockMvc.perform(get("/deleteCard/" + cardA.getId()).session(sessionB))
                .andExpect(status().is3xxRedirection());

        // Verify cardA was NOT deleted
        assertTrue(cardRepo.findById(cardA.getId()).isPresent(), "User A's identity card must remain protected from User B");

        // Clean up
        cardRepo.delete(cardA);
    }

    @Test
    @DisplayName("IDOR Defense: User B cannot delete User A's vault credential")
    public void testCrossUserCredentialIdorBlocked() throws Exception {
        Credential credA = new Credential();
        credA.setTitle("Alpha_Production_Database");
        credA.setUsername("alpha_admin");
        credA.setSecretValue("SuperSecretProdKey_2026!");
        credA.setCategory("DATABASE");
        credA.setUser(userA);
        credA = credRepo.save(credA);

        MockHttpSession sessionB = new MockHttpSession();
        sessionB.setAttribute("loggedInUser", userB);
        sessionB.setAttribute("vault_unlocked", true);

        mockMvc.perform(get("/deleteSecret/" + credA.getId()).session(sessionB))
                .andExpect(status().is3xxRedirection());

        // Verify credA was NOT deleted
        assertTrue(credRepo.findById(credA.getId()).isPresent(), "User A's credential must remain protected from User B");

        // Clean up
        credRepo.delete(credA);
    }

    @Test
    @DisplayName("IDOR Defense: User B cannot delete User A's document")
    public void testCrossUserDocumentIdorBlocked() throws Exception {
        Document docA = new Document();
        docA.setFileName("confidential_alpha_plan.pdf");
        docA.setFileType("application/pdf");
        docA.setCategory("LEGAL");
        docA.setUploadTime(LocalDateTime.now());
        docA.setUser(userA);
        docA = docRepo.save(docA);

        MockHttpSession sessionB = new MockHttpSession();
        sessionB.setAttribute("loggedInUser", userB);
        sessionB.setAttribute("vault_unlocked", true);

        mockMvc.perform(get("/deleteDoc/" + docA.getId()).session(sessionB))
                .andExpect(status().is3xxRedirection());

        // Verify docA was NOT deleted
        assertTrue(docRepo.findById(docA.getId()).isPresent(), "User A's document must remain protected from User B");

        // Clean up
        docRepo.delete(docA);
    }

    @Test
    @DisplayName("Path Traversal Defense: Block path traversal attempts on /api/vault/download/")
    public void testPathTraversalDownloadBlocked() throws Exception {
        MockHttpSession sessionA = new MockHttpSession();
        sessionA.setAttribute("loggedInUser", userA);

        // Attempt directory traversal sequences
        mockMvc.perform(get("/api/vault/download/..%2f..%2fapplication.properties").session(sessionA))
                .andExpect(status().is4xxClientError());

        mockMvc.perform(get("/api/vault/download/../../application.properties").session(sessionA))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @DisplayName("Credential Locker Encryption: AES-256-GCM round-trip and database ciphertext format")
    public void testCredentialAesGcmEncryptionRoundTrip() {
        String rawSecret = "EnterpriseVaultSecret#2026_LiveKey!";

        Credential cred = new Credential();
        cred.setTitle("Enterprise_Master_Key");
        cred.setUsername("vault_root");
        cred.setSecretValue(rawSecret);
        cred.setCategory("KEYS");
        cred.setUser(userA);

        cred = credRepo.save(cred);
        assertNotNull(cred.getId());

        // Load via repository
        Credential loaded = credRepo.findById(cred.getId()).orElse(null);
        assertNotNull(loaded);
        assertEquals(rawSecret, loaded.getSecretValue(), "Decrypted secret must match original plaintext");

        // Verify direct converter behavior
        AesGcmCryptoConverter converter = new AesGcmCryptoConverter();
        String encrypted = converter.convertToDatabaseColumn(rawSecret);
        assertTrue(encrypted.startsWith("ENC:"), "Ciphertext must be prefixed with ENC:");
        assertNotEquals(rawSecret, encrypted, "Raw secret must not be stored in plaintext");

        String decrypted = converter.convertToEntityAttribute(encrypted);
        assertEquals(rawSecret, decrypted, "Decryption must recover the original secret");

        // Clean up
        credRepo.delete(cred);
    }

    @Test
    @DisplayName("Legacy Backward Compatibility: Existing plaintext credentials read cleanly without errors")
    public void testLegacyPlaintextCompatibility() {
        AesGcmCryptoConverter converter = new AesGcmCryptoConverter();
        String legacyPlaintext = "LegacyUnencryptedSecret12345";

        // If the database has a legacy unencrypted string without ENC:, it should be returned directly
        String result = converter.convertToEntityAttribute(legacyPlaintext);
        assertEquals(legacyPlaintext, result, "Legacy plaintext must be preserved without throwing decryption errors");
    }

    @Test
    @DisplayName("Security Headers: Verify X-Content-Type-Options, Referrer-Policy, and Frame-Options")
    public void testSecurityHeadersConfigured() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Referrer-Policy", "strict-origin-when-cross-origin"))
                .andExpect(header().string("X-Frame-Options", "SAMEORIGIN"));
    }

    @Test
    @DisplayName("Rate Limiting: Verify rate-limiter service protects against rapid automated requests")
    public void testRateLimitingBehavior() {
        String testKey = "test_rate_limiter_client";
        rateLimitingService.reset(testKey);

        // 3 requests allowed within 10 seconds
        assertTrue(rateLimitingService.tryAcquire(testKey, 3, 10));
        assertTrue(rateLimitingService.tryAcquire(testKey, 3, 10));
        assertTrue(rateLimitingService.tryAcquire(testKey, 3, 10));

        // 4th request must be rejected
        assertFalse(rateLimitingService.tryAcquire(testKey, 3, 10), "Request exceeding the limit must be rejected");

        // Reset
        rateLimitingService.reset(testKey);
        assertTrue(rateLimitingService.tryAcquire(testKey, 3, 10), "Should allow request after reset");
    }

    @Test
    @DisplayName("Executable Upload Protection: Restrict dangerous executable files")
    public void testExecutableUploadBlocked() {
        MockMultipartFile executableFile = new MockMultipartFile(
                "file",
                "malicious_payload.exe",
                "application/x-msdownload",
                "MZ_TEST_BINARY_CONTENT".getBytes()
        );

        int initialDocCount = docRepo.findByUserId(userA.getId()).size();

        // Attempt to store dangerous executable
        docService.store(executableFile, "MISC", 0.0, null, userA);

        int postDocCount = docRepo.findByUserId(userA.getId()).size();
        assertEquals(initialDocCount, postDocCount, "Executable file must not be persisted into user documents");
    }
}
