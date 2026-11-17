package com.example.life;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class VaultRoutingAndSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private IdentityCardRepository cardRepo;

    @Autowired
    private DocumentRepository docRepo;

    @Autowired
    private CredentialRepository credRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ResourceLoader resourceLoader;

    private User testUser;
    private MockHttpSession session;

    @BeforeEach
    public void setup() {
        testUser = userRepo.findByEmail("vault_route_tester@example.com");
        if (testUser == null) {
            testUser = new User();
            testUser.setEmail("vault_route_tester@example.com");
            testUser.setFirstName("Vault");
            testUser.setLastName("Tester");
            testUser.setRole("ROLE_USER");
            testUser.setPassword("SecretPass123!");
            testUser.setVaultPassword("VaultMaster999#");
        }
        testUser.setSubscriptionTier(SubscriptionTier.PRO_COMMANDER);
        testUser.setActive(true);
        testUser = userRepo.save(testUser);

        cardRepo.deleteAll(cardRepo.findByUserId(testUser.getId()));
        credRepo.deleteAll(credRepo.findByUserId(testUser.getId()));

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(
                new UsernamePasswordAuthenticationToken(testUser.getEmail(), "SecretPass123!",
                        Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER")))
        );

        session = new MockHttpSession();
        session.setAttribute("SPRING_SECURITY_CONTEXT", securityContext);
        session.setAttribute("loggedInUser", testUser);
    }

    @Test
    @DisplayName("Step 1: Dashboard links pass intended destinations via redirect parameter")
    public void testDashboardLinksHaveRedirectParameter() throws Exception {
        Resource resource = resourceLoader.getResource("classpath:templates/dashboard.html");
        try (InputStream is = resource.getInputStream()) {
            String content = new String(is.readAllBytes(), StandardCharsets.UTF_8);

            // Pocket Lawyer link
            assertTrue(content.contains("href=\"/digital-vault?redirect=/pocket-lawyer\""),
                    "Dashboard must contain redirect link for Pocket Lawyer AI");

            // Sub-vault links
            assertTrue(content.contains("href=\"/digital-vault?redirect=/digital/identity\""),
                    "Dashboard must contain redirect link for Identity Matrix");
            assertTrue(content.contains("href=\"/digital-vault?redirect=/digital/secrets\""),
                    "Dashboard must contain redirect link for Credential Locker");
            assertTrue(content.contains("href=\"/digital-vault?redirect=/digital/subs\""),
                    "Dashboard must contain redirect link for Subscriptions");
            assertTrue(content.contains("href=\"/digital-vault?redirect=/digital/assets\""),
                    "Dashboard must contain redirect link for Physical Assets");
        }
    }

    @Test
    @DisplayName("Step 2: digital-vault.html authentication form enforces method=POST and captures redirectUrl")
    public void testAuthFormEnforcesPostAndCapturesRedirectUrl() throws Exception {
        Resource resource = resourceLoader.getResource("classpath:templates/digital-vault.html");
        try (InputStream is = resource.getInputStream()) {
            String content = new String(is.readAllBytes(), StandardCharsets.UTF_8);

            // Form action and method
            assertTrue(content.contains("<form th:action=\"@{/api/vault/unlock}\" method=\"POST\">"),
                    "Auth form must strictly specify th:action=\"@{/api/vault/unlock}\" method=\"POST\"");

            // Hidden input capturing param.redirect
            assertTrue(content.contains("<input type=\"hidden\" name=\"redirectUrl\" th:value=\"${param.redirect}\">"),
                    "Auth form must include hidden input capturing ${param.redirect}");
        }
    }

    @Test
    @DisplayName("Step 3: Successful vault unlock with redirectUrl routes to requested destination")
    public void testSuccessfulUnlockRoutesToRequestedDestination() throws Exception {
        mockMvc.perform(post("/api/vault/unlock")
                        .param("password", "VaultMaster999#")
                        .param("redirectUrl", "/pocket-lawyer")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pocket-lawyer"));

        // Verify session state
        assertTrue(Boolean.TRUE.equals(session.getAttribute("vault_unlocked")),
                "Session must record vault_unlocked = true");
        assertFalse(Boolean.TRUE.equals(session.getAttribute("isFakeVault")),
                "Session isFakeVault must be false for normal master password");
    }

    @Test
    @DisplayName("Step 3: Successful unlock with Identity Matrix redirect routes to /digital/identity")
    public void testSuccessfulUnlockRoutesToIdentityMatrix() throws Exception {
        mockMvc.perform(post("/api/vault/unlock")
                        .param("password", "VaultMaster999#")
                        .param("redirectUrl", "/digital/identity")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/identity"));

        assertTrue(Boolean.TRUE.equals(session.getAttribute("vault_unlocked")));
        assertEquals("IDENTITY", session.getAttribute("active_vault_module"));
    }

    @Test
    @DisplayName("Step 3: Successful unlock without redirectUrl falls back to /digital-vault-dashboard")
    public void testSuccessfulUnlockWithoutRedirectFallsBackToDashboard() throws Exception {
        mockMvc.perform(post("/api/vault/unlock")
                        .param("password", "VaultMaster999#")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault-dashboard"));

        assertTrue(Boolean.TRUE.equals(session.getAttribute("vault_unlocked")));
        assertEquals("FILES", session.getAttribute("active_vault_module"));
    }

    @Test
    @DisplayName("Step 3: Successful unlock with empty redirectUrl falls back to /digital-vault-dashboard")
    public void testSuccessfulUnlockWithEmptyRedirectFallsBackToDashboard() throws Exception {
        mockMvc.perform(post("/api/vault/unlock")
                        .param("password", "VaultMaster999#")
                        .param("redirectUrl", "")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault-dashboard"));

        assertTrue(Boolean.TRUE.equals(session.getAttribute("vault_unlocked")));
        assertEquals("FILES", session.getAttribute("active_vault_module"));
    }

    @Test
    @DisplayName("Security: Failed password attempts NEVER expose password in URL and preserve redirect param")
    public void testFailedUnlockDoesNotExposePasswordAndPreservesRedirect() throws Exception {
        mockMvc.perform(post("/api/vault/unlock")
                        .param("password", "SuperSecretWrongPassword")
                        .param("redirectUrl", "/pocket-lawyer")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault?redirect=/pocket-lawyer&error=invalid"));

        // Check password is NOT in redirected URL
        assertFalse(Boolean.TRUE.equals(session.getAttribute("vault_unlocked")),
                "Vault must remain locked on wrong password");
    }

    @Test
    @DisplayName("Duress Protocol: Stealth PIN redirects to destination under decoy vault mode")
    public void testDuressProtocolRedirectsCorrectly() throws Exception {
        // "0000" is a universal duress PIN trigger
        mockMvc.perform(post("/api/vault/unlock")
                        .param("password", "0000")
                        .param("redirectUrl", "/digital/secrets")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/secrets"));

        assertTrue(Boolean.TRUE.equals(session.getAttribute("vault_unlocked")));
        assertTrue(Boolean.TRUE.equals(session.getAttribute("isFakeVault")),
                "isFakeVault must be true under duress");
        assertEquals("SECRETS", session.getAttribute("active_vault_module"));
    }

    @Test
    @DisplayName("Pocket Lawyer gateway: Redirects to vault auth when locked and audit when unlocked")
    public void testPocketLawyerGatewayRouting() throws Exception {
        // 1. When locked
        session.removeAttribute("vault_unlocked");
        mockMvc.perform(get("/pocket-lawyer").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault?redirect=/pocket-lawyer"));

        // 2. When unlocked
        session.setAttribute("vault_unlocked", true);
        mockMvc.perform(get("/pocket-lawyer").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault?audit=true"));
    }

    // =========================================================================
    // NEW REGRESSION TESTS FOR REQUIREMENTS A, B, C, D, E, F, G, H
    // =========================================================================

    @Test
    @DisplayName("Test A: Entering Digital Vault from outside while locked requests password")
    public void testEnterDigitalVaultWhileLockedRequiresPassword() throws Exception {
        session.removeAttribute("vault_unlocked");
        session.removeAttribute("active_vault_module");

        mockMvc.perform(get("/digital-vault").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault"))
                .andExpect(model().attribute("isVaultLocked", true));
    }

    @Test
    @DisplayName("Test B: Category switching within Set Files does NOT request password")
    public void testCategorySwitchingDoesNotPrompt() throws Exception {
        // Unlock Set Files
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "FILES");

        // Switch to BILLS
        mockMvc.perform(get("/digital").param("folder", "BILL").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault-folder-view"))
                .andExpect(model().attribute("isVaultLocked", false))
                .andExpect(model().attribute("currentFolder", "BILL"));

        // Switch to IMAGES
        mockMvc.perform(get("/digital").param("folder", "IMAGE").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault-folder-view"))
                .andExpect(model().attribute("isVaultLocked", false))
                .andExpect(model().attribute("currentFolder", "IMAGE"));

        // Switch to CODE (PROJECT)
        mockMvc.perform(get("/digital").param("folder", "PROJECT").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault-folder-view"))
                .andExpect(model().attribute("isVaultLocked", false))
                .andExpect(model().attribute("currentFolder", "PROJECT"));

        // Switch to ID DOCS (IDENTITY)
        mockMvc.perform(get("/digital").param("folder", "IDENTITY").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault-folder-view"))
                .andExpect(model().attribute("isVaultLocked", false))
                .andExpect(model().attribute("currentFolder", "IDENTITY"));

        // Sort by name
        mockMvc.perform(get("/digital").param("sortBy", "name").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault-folder-view"))
                .andExpect(model().attribute("isVaultLocked", false));
    }

    @Test
    @DisplayName("Test C: Leaving vault for Dashboard automatically locks vault server-side")
    public void testLeavingToDashboardLocksVault() throws Exception {
        // Unlock vault
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "FILES");

        // Navigate to Dashboard
        mockMvc.perform(get("/dashboard").session(session))
                .andExpect(status().isOk());

        // Verify session attributes are cleared
        assertNull(session.getAttribute("vault_unlocked"), "vault_unlocked must be cleared after leaving to Dashboard");
        assertNull(session.getAttribute("active_vault_module"), "active_vault_module must be cleared after leaving to Dashboard");

        // Returning to Digital Vault must require password verification
        mockMvc.perform(get("/digital-vault").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault"))
                .andExpect(model().attribute("isVaultLocked", true));
    }

    @Test
    @DisplayName("Test C2: Leaving vault for Career or Wellness automatically locks vault server-side")
    public void testLeavingToCareerOrWellnessLocksVault() throws Exception {
        // 1. Career
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "FILES");

        mockMvc.perform(get("/career").session(session))
                .andExpect(status().isOk());

        assertNull(session.getAttribute("vault_unlocked"));
        assertNull(session.getAttribute("active_vault_module"));

        // 2. Wellness
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "IDENTITY");

        mockMvc.perform(get("/wellness").session(session))
                .andExpect(status().isOk());

        assertNull(session.getAttribute("vault_unlocked"));
        assertNull(session.getAttribute("active_vault_module"));
    }

    @Test
    @DisplayName("Test D: Identity Matrix delete card deletes item and does NOT trigger vault password prompt")
    public void testIdentityMatrixDeleteCardDoesNotPrompt() throws Exception {
        // Create synthetic identity card
        IdentityCard card = new IdentityCard();
        card.setCardName("TEST_DRIVING_LICENSE");
        card.setCardHolder("VAULT TESTER");
        card.setCardNumber("DL-9876543210");
        card.setExpiryDate("2030-12-31");
        card.setColorTheme("neon");
        card.setUser(testUser);
        card = cardRepo.save(card);
        Long cardId = card.getId();

        // Unlock Identity Matrix
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "IDENTITY");

        // Perform POST delete
        mockMvc.perform(post("/deleteCard/" + cardId).session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/identity?deleted=true"));

        // Verify card was deleted from DB
        assertFalse(cardRepo.findById(cardId).isPresent(), "Card must be deleted from database");

        // Follow redirect to /digital/identity?deleted=true
        mockMvc.perform(get("/digital/identity").param("deleted", "true").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("identity"))
                .andExpect(model().attributeExists("cards"));

        // Session must remain unlocked in IDENTITY module
        assertTrue(Boolean.TRUE.equals(session.getAttribute("vault_unlocked")), "Session must remain unlocked after deletion");
        assertEquals("IDENTITY", session.getAttribute("active_vault_module"), "Active module must remain IDENTITY");
    }

    @Test
    @DisplayName("Test E: Module transition from Set Files to Identity Matrix requires module authentication")
    public void testModuleTransitionFilesToIdentityMatrix() throws Exception {
        // Currently unlocked only for FILES
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "FILES");

        // Direct GET to /digital/identity is redirected to auth gate
        mockMvc.perform(get("/digital/identity").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault?redirect=/digital/identity"));

        // Lock screen renders with Identity Matrix destination
        mockMvc.perform(get("/digital-vault").param("redirect", "/digital/identity").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault"))
                .andExpect(model().attribute("isVaultLocked", true))
                .andExpect(model().attribute("targetModuleName", "Identity Matrix"));
    }

    @Test
    @DisplayName("Test E2: Module transition from Identity Matrix to Credential Locker requires module authentication")
    public void testModuleTransitionIdentityToCredentialLocker() throws Exception {
        // Currently unlocked only for IDENTITY
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "IDENTITY");

        // Direct GET to /digital/secrets is redirected to auth gate
        mockMvc.perform(get("/digital/secrets").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault?redirect=/digital/secrets"));

        // Lock screen renders with Credential Locker destination
        mockMvc.perform(get("/digital-vault").param("redirect", "/digital/secrets").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault"))
                .andExpect(model().attribute("isVaultLocked", true))
                .andExpect(model().attribute("targetModuleName", "Credential Locker"));
    }

    @Test
    @DisplayName("Test F: Same-module actions inside Credential Locker stay unlocked")
    public void testSameModuleActionsInsideSecretsRemainUnlocked() throws Exception {
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "SECRETS");

        mockMvc.perform(get("/digital/secrets").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("secrets"));

        // Add secret inside Credential Locker
        mockMvc.perform(post("/addSecret")
                        .param("title", "Test API Key")
                        .param("secretValue", "sk_test_123456789")
                        .param("category", "API")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/secrets"));

        assertTrue(Boolean.TRUE.equals(session.getAttribute("vault_unlocked")));
        assertEquals("SECRETS", session.getAttribute("active_vault_module"));
    }

    @Test
    @DisplayName("Test H: Empty category displays normal empty state without locking vault")
    public void testEmptyCategoryDisplaysEmptyStateWithoutLocking() throws Exception {
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "FILES");

        // Query an empty or non-existent category
        mockMvc.perform(get("/digital").param("folder", "NON_EXISTENT_FOLDER_XYZ").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault-folder-view"))
                .andExpect(model().attribute("isVaultLocked", false))
                .andExpect(model().attribute("currentFolder", "NON_EXISTENT_FOLDER_XYZ"));
    }

    // =========================================================================
    // TESTS FOR STEP 1, 2, 3: SESSION STATE MANAGEMENT & CATEGORY ROUTING
    // =========================================================================

    @Test
    @DisplayName("Step 1: Successful vault unlock stores 'vaultUnlocked' flag in HTTP session")
    public void testStep1SetSessionStateOnUnlock() throws Exception {
        session.removeAttribute("vaultUnlocked");
        session.removeAttribute("vault_unlocked");

        mockMvc.perform(post("/api/vault/unlock")
                        .param("password", "VaultMaster999#")
                        .param("redirectUrl", "/digital")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital"));

        assertTrue(Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")),
                "Session must record vaultUnlocked = true upon successful authentication");
        assertTrue(Boolean.TRUE.equals(session.getAttribute("vault_unlocked")),
                "Session must also maintain vault_unlocked = true for backward compatibility");
        assertEquals("FILES", session.getAttribute("active_vault_module"));
    }

    @Test
    @DisplayName("Step 2: Sub-category GET routes render directly when vaultUnlocked is true in session")
    public void testStep2VerifyStateOnSubCategoryNavigationWhenUnlocked() throws Exception {
        session.setAttribute("vaultUnlocked", true);
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "FILES");

        // 1. Bills
        mockMvc.perform(get("/digital-vault/bills").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault-folder-view"))
                .andExpect(model().attribute("currentFolder", "BILL"))
                .andExpect(model().attribute("isVaultLocked", false));

        // 2. Images
        mockMvc.perform(get("/digital-vault/images").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault-folder-view"))
                .andExpect(model().attribute("currentFolder", "IMAGE"))
                .andExpect(model().attribute("isVaultLocked", false));

        // 3. Documents
        mockMvc.perform(get("/digital-vault/documents").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault-folder-view"))
                .andExpect(model().attribute("currentFolder", "DOCUMENT"))
                .andExpect(model().attribute("isVaultLocked", false));

        // 4. Codes
        mockMvc.perform(get("/digital-vault/codes").session(session))
                .andExpect(status().isOk())
                .andExpect(view().name("digital-vault-folder-view"))
                .andExpect(model().attribute("currentFolder", "PROJECT"))
                .andExpect(model().attribute("isVaultLocked", false));
    }

    @Test
    @DisplayName("Step 2: Sub-category GET routes redirect to vault password prompt when locked")
    public void testStep2VerifyStateOnSubCategoryNavigationWhenLocked() throws Exception {
        session.removeAttribute("vaultUnlocked");
        session.removeAttribute("vault_unlocked");

        // 1. Bills
        mockMvc.perform(get("/digital-vault/bills").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault"));

        // 2. Images
        mockMvc.perform(get("/digital-vault/images").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault"));

        // 3. Documents
        mockMvc.perform(get("/digital-vault/documents").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault"));

        // 4. Codes
        mockMvc.perform(get("/digital-vault/codes").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault"));
    }

    @Test
    @DisplayName("Step 3: Lock Vault endpoints explicitly remove 'vaultUnlocked' from HTTP session")
    public void testStep3SecureSessionTerminationOnLockVault() throws Exception {
        // Unlock first
        session.setAttribute("vaultUnlocked", true);
        session.setAttribute("vault_unlocked", true);
        session.setAttribute("active_vault_module", "FILES");

        // Call /lockVault
        mockMvc.perform(get("/lockVault").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        assertNull(session.getAttribute("vaultUnlocked"), "vaultUnlocked must be cleared by /lockVault");
        assertNull(session.getAttribute("vault_unlocked"), "vault_unlocked must be cleared by /lockVault");

        // Unlock again and call /api/vault/lock
        session.setAttribute("vaultUnlocked", true);
        session.setAttribute("vault_unlocked", true);

        mockMvc.perform(post("/api/vault/lock").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertFalse(Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")), "vaultUnlocked must be cleared by /api/vault/lock");
        assertFalse(Boolean.TRUE.equals(session.getAttribute("vault_unlocked")), "vault_unlocked must be cleared by /api/vault/lock");
    }

    @Test
    @DisplayName("Step 3: Global Logout clears session and revokes vaultUnlocked state")
    public void testStep3SecureSessionTerminationOnLogout() throws Exception {
        session.setAttribute("vaultUnlocked", true);
        session.setAttribute("vault_unlocked", true);

        mockMvc.perform(get("/logout").session(session))
                .andExpect(status().is3xxRedirection());

        assertTrue(session.isInvalid(), "Session must be invalidated on logout, clearing vaultUnlocked state");
    }
}
