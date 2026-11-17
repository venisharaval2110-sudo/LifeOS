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

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class SubscriptionSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepo;
    @Autowired
    private IdentityCardRepository cardRepo;
    @Autowired
    private CredentialRepository credRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User testUser;
    private MockHttpSession session;

    @BeforeEach
    public void setup() {
        testUser = userRepo.findByEmail("sub_test@example.com");
        if (testUser == null) {
            testUser = new User();
            testUser.setEmail("sub_test@example.com");
            testUser.setFirstName("Sub");
            testUser.setLastName("Tester");
            testUser.setRole("ROLE_USER");
            testUser.setSubscriptionTier(SubscriptionTier.FREE);
            testUser.setTrialExpirationDate(LocalDateTime.now().plusDays(7));
            testUser.setActive(true);
            testUser.setPassword(passwordEncoder.encode("Password123!"));
            testUser.setVaultPassword("VaultSecret123!");
            testUser = userRepo.save(testUser);
        } else {
            testUser.setSubscriptionTier(SubscriptionTier.FREE);
            testUser.setBillingActive(false);
            testUser.setTrialExpirationDate(LocalDateTime.now().plusDays(7));
            testUser = userRepo.save(testUser);
        }

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(
                new UsernamePasswordAuthenticationToken(testUser.getEmail(), "Password123!",
                        Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER")))
        );
        SecurityContextHolder.setContext(securityContext);

        session = new MockHttpSession();
        session.setAttribute("SPRING_SECURITY_CONTEXT", securityContext);
        session.setAttribute("loggedInUser", testUser);
        session.setAttribute("vault_unlocked", true);
    }

    @Test
    @DisplayName("New user registration automatically grants FREE tier and 7-day all-access trial")
    public void testNewUserRegistrationGetsFreeTierAndSevenDayTrial() throws Exception {
        String uniqueEmail = "new_user_" + System.currentTimeMillis() + "@example.com";
        mockMvc.perform(post("/register")
                .param("email", uniqueEmail)
                .param("password", "SecureP@ss123")
                .param("fullName", "Trial Explorer")
                .param("action", "register"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered=true"));

        User created = userRepo.findByEmail(uniqueEmail);
        assertNotNull(created, "User should be persisted");
        assertEquals(SubscriptionTier.FREE, created.getSubscriptionTier(), "New user must start at FREE tier");
        assertNotNull(created.getTrialExpirationDate(), "Trial expiration date must be populated");
        assertTrue(created.isTrialActive(), "7-day trial should be currently active");
        assertFalse(created.isTrialExpired(), "7-day trial should not be expired yet");
        assertTrue(created.getTrialDaysRemaining() >= 6, "Trial should have ~7 days remaining");
        assertTrue(created.hasPremiumAccess(SubscriptionTier.COMMANDER), "Active trial grants Commander access");
        assertTrue(created.hasPremiumAccess(SubscriptionTier.PRO_COMMANDER), "Active trial grants Pro Commander access");
    }

    @Test
    @DisplayName("FREE tier user is strictly blocked from Commander (Scanner) and Pro (Lawyer) endpoints")
    public void testFreeTierUserBlockedFromPaidFeatures() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.FREE);
        testUser.setTrialExpirationDate(LocalDateTime.now().plusDays(6));
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);

        // 1. Access Pocket Lawyer contract library is forbidden
        mockMvc.perform(get("/api/legal/contracts").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("PRO_COMMANDER"));

        // 2. Access Pocket Lawyer gateway redirects with subscription required
        mockMvc.perform(get("/pocket-lawyer").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/subscription?error=upgrade_required&feature=lawyer"));

        // 3. Access Bill Scanner is forbidden
        MockMultipartFile scanFile = new MockMultipartFile(
                "file", "bill.png", "image/png", "sample dummy bill".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/scanner/bill").file(scanFile).session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("COMMANDER"));
    }

    @Test
    @DisplayName("Expired trial: FREE user is strictly blocked from Commander scanner endpoints with 403 UPGRADE_REQUIRED")
    public void testExpiredTrialBlocksCommanderEndpoints() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.FREE);
        testUser.setTrialExpirationDate(LocalDateTime.now().minusDays(1));
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);

        MockMultipartFile scanFile = new MockMultipartFile(
                "file", "invoice.png", "image/png", "invoice image bytes".getBytes(StandardCharsets.UTF_8));

        // 1. Dedicated Bill Scanner REST endpoint returns 403 JSON
        mockMvc.perform(multipart("/api/scanner/bill").file(scanFile).session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("COMMANDER"));

        // 2. Upload Document with BILL category and no amount redirects to subscription with upgrade required
        mockMvc.perform(multipart("/uploadDocument")
                .file(scanFile)
                .param("category", "BILL")
                .param("amount", "0.0")
                .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/subscription?error=upgrade_required&feature=scanner"));
    }

    @Test
    @DisplayName("Expired trial: FREE user is strictly blocked from Pro Commander (Lawyer AI & Audit) endpoints with 403 UPGRADE_REQUIRED")
    public void testExpiredTrialBlocksProCommanderEndpoints() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.FREE);
        testUser.setTrialExpirationDate(LocalDateTime.now().minusDays(2));
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);

        // 1. GET /api/legal/contracts
        mockMvc.perform(get("/api/legal/contracts").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("PRO_COMMANDER"));

        // 2. GET /api/lawyer/contracts alias
        mockMvc.perform(get("/api/lawyer/contracts").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("PRO_COMMANDER"));

        // 3. POST /api/legal/analyze
        MockMultipartFile contractFile = new MockMultipartFile(
                "file", "lease.txt", "text/plain", "Landlord agreement terms".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/legal/analyze").file(contractFile).session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("PRO_COMMANDER"));

        // 4. POST /api/lawyer/analyze alias
        mockMvc.perform(multipart("/api/lawyer/analyze").file(contractFile).session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("PRO_COMMANDER"));

        // 5. POST /api/legal/chat
        mockMvc.perform(post("/api/legal/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\": \"Explain section 4\"}")
                .session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("PRO_COMMANDER"));

        // 6. GET /file-logs (Advanced Audit)
        mockMvc.perform(get("/file-logs").param("fileName", "test.pdf").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("PRO_COMMANDER"));

        // 7. GET /pocket-lawyer gateway
        mockMvc.perform(get("/pocket-lawyer").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/subscription?error=upgrade_required&feature=lawyer"));
    }

    @Test
    @DisplayName("Upgraded COMMANDER user: Allowed to access scanner even with expired trial, but blocked from Pro Lawyer AI")
    public void testCommanderUserAccessLevels() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.COMMANDER);
        testUser.setTrialExpirationDate(LocalDateTime.now().minusDays(15));
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);

        // Allowed: Automated Bill Scanning
        MockMultipartFile scanFile = new MockMultipartFile(
                "file", "bill.png", "image/png", "sample bill".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/scanner/bill").file(scanFile).session(session))
                .andExpect(status().isOk());

        // Blocked: Pocket Lawyer AI (requires PRO_COMMANDER)
        mockMvc.perform(get("/api/legal/contracts").session(session))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("PRO_COMMANDER"));
    }

    @Test
    @DisplayName("Upgraded PRO_COMMANDER user: Allowed to access both scanner and lawyer AI with expired trial")
    public void testProCommanderUserFullAccess() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.PRO_COMMANDER);
        testUser.setTrialExpirationDate(LocalDateTime.now().minusDays(30));
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);

        // Allowed: Scanner
        MockMultipartFile scanFile = new MockMultipartFile(
                "file", "bill.png", "image/png", "sample bill".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/scanner/bill").file(scanFile).session(session))
                .andExpect(status().isOk());

        // Allowed: Lawyer AI
        mockMvc.perform(get("/api/legal/contracts").session(session))
                .andExpect(status().isOk());

        mockMvc.perform(get("/pocket-lawyer").session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault?audit=true"));
    }

    @Test
    @DisplayName("API /api/user/phone updates phone number and persists in DB")
    public void testUpdatePhoneApiSuccess() throws Exception {
        mockMvc.perform(post("/api/user/phone")
                .param("phoneNumber", "9898440985")
                .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.phoneNumber").value("9898440985"));

        User refreshed = userRepo.findById(testUser.getId()).orElseThrow();
        assertEquals("9898440985", refreshed.getPhoneNumber());
    }

    @Test
    @DisplayName("API /api/user/phone rejects invalid short phone number with 400 Bad Request")
    public void testUpdatePhoneApiValidation() throws Exception {
        mockMvc.perform(post("/api/user/phone")
                .param("phoneNumber", "123")
                .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @DisplayName("API /api/checkout/send-otp: Zero OTP disclosure on frontend; dynamic 6-digit OTP held strictly in session")
    public void testSendOtpSuccessZeroExposure() throws Exception {
        mockMvc.perform(post("/api/checkout/send-otp")
                .param("tier", "PRO_COMMANDER")
                .param("phoneNumber", "9898440985")
                .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.tier").value("PRO_COMMANDER"))
                .andExpect(jsonPath("$.otp").doesNotExist()) // Zero OTP disclosure!
                .andExpect(jsonPath("$.maskedPhone").value(containsString("******0985")))
                .andExpect(jsonPath("$.maskedEmail").exists())
                .andExpect(jsonPath("$.cooldownSeconds").value(60))
                .andExpect(jsonPath("$.expirySeconds").value(300));

        assertNotNull(session.getAttribute("CHECKOUT_OTP"));
        assertEquals(6, session.getAttribute("CHECKOUT_OTP").toString().length());
        assertNotNull(session.getAttribute("CHECKOUT_OTP_TIME"));
        assertNotNull(session.getAttribute("CHECKOUT_OTP_LAST_SENT"));
    }

    @Test
    @DisplayName("API /api/checkout/send-otp enforces 60-second cooldown rate limit")
    public void testSendOtpRateLimitCooldown() throws Exception {
        session.setAttribute("CHECKOUT_OTP_LAST_SENT", System.currentTimeMillis() - 20000); // sent 20s ago

        mockMvc.perform(post("/api/checkout/send-otp")
                .param("tier", "PRO_COMMANDER")
                .param("phoneNumber", "9898440985")
                .session(session))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Please wait")));
    }

    @Test
    @DisplayName("API /api/checkout/verify-otp standard mode: validates OTP, consumes challenge, marks identity verified without premature tier upgrade")
    public void testVerifyOtpStandardPaymentMode() throws Exception {
        session.setAttribute("CHECKOUT_OTP", "654321");
        session.setAttribute("CHECKOUT_OTP_TIME", System.currentTimeMillis());
        session.setAttribute("CHECKOUT_OTP_TIER", "PRO_COMMANDER");

        mockMvc.perform(post("/api/checkout/verify-otp")
                .param("otp", "654321")
                .param("tier", "PRO_COMMANDER")
                .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.mode").value("PAYMENT"))
                .andExpect(jsonPath("$.tier").value("PRO_COMMANDER"));

        // Single-use challenge consumed
        assertNull(session.getAttribute("CHECKOUT_OTP"));
        assertNull(session.getAttribute("CHECKOUT_OTP_TIME"));
        assertEquals(true, session.getAttribute("CHECKOUT_IDENTITY_VERIFIED"));

        // User must NOT be activated in DB until Razorpay payment succeeds
        User refreshed = userRepo.findById(testUser.getId()).orElseThrow();
        assertFalse(refreshed.isBillingActive());
    }

    @Test
    @DisplayName("API /api/checkout/verify-otp rejects incorrect OTP with 400 Bad Request and decrements attempts")
    public void testVerifyOtpInvalidCode() throws Exception {
        session.setAttribute("CHECKOUT_OTP", "654321");
        session.setAttribute("CHECKOUT_OTP_TIME", System.currentTimeMillis());
        session.setAttribute("CHECKOUT_OTP_TIER", "PRO_COMMANDER");

        mockMvc.perform(post("/api/checkout/verify-otp")
                .param("otp", "000000")
                .param("tier", "PRO_COMMANDER")
                .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("4 attempts remaining")));

        User refreshed = userRepo.findById(testUser.getId()).orElseThrow();
        assertNotEquals(SubscriptionTier.PRO_COMMANDER, refreshed.getSubscriptionTier());
    }

    @Test
    @DisplayName("API /api/checkout/verify-otp rejects expired OTP (> 5 minutes)")
    public void testVerifyOtpExpiredCode() throws Exception {
        session.setAttribute("CHECKOUT_OTP", "654321");
        session.setAttribute("CHECKOUT_OTP_TIME", System.currentTimeMillis() - 350000); // 350 seconds old
        session.setAttribute("CHECKOUT_OTP_TIER", "PRO_COMMANDER");

        mockMvc.perform(post("/api/checkout/verify-otp")
                .param("otp", "654321")
                .session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("expired")));
    }

    @Test
    @DisplayName("API /api/checkout/verify-otp locks out after 5 consecutive failed attempts")
    public void testVerifyOtpMaxAttemptsLockout() throws Exception {
        session.setAttribute("CHECKOUT_OTP", "654321");
        session.setAttribute("CHECKOUT_OTP_TIME", System.currentTimeMillis());
        session.setAttribute("CHECKOUT_OTP_TIER", "PRO_COMMANDER");
        session.setAttribute("CHECKOUT_OTP_ATTEMPTS", 4); // 4 attempts already made

        // 5th failed attempt should trigger lockout
        mockMvc.perform(post("/api/checkout/verify-otp")
                .param("otp", "111111")
                .session(session))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(containsString("Maximum verification attempts exceeded")));

        // Challenge destroyed from session
        assertNull(session.getAttribute("CHECKOUT_OTP"));
    }

    @Test
    @DisplayName("Free tier user is strictly limited to 2 Identity Cards; 3rd card is blocked with error=limit_reached")
    public void testFreeTierIdentityCardLimitEnforcement() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.FREE);
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);
        session.setAttribute("vaultUnlocked", true);
        session.setAttribute("vault_unlocked", true);

        // Clean up any existing cards for this user
        cardRepo.deleteAll(cardRepo.findByUserId(testUser.getId()));

        // Add 1st card -> SUCCESS
        mockMvc.perform(post("/addCard")
                        .param("cardName", "Passport")
                        .param("cardHolder", "Test User")
                        .param("cardNumber", "1111-2222-3333")
                        .param("expiryDate", "2028-12-31")
                        .param("colorTheme", "gold")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/identity"));

        assertEquals(1, cardRepo.findByUserId(testUser.getId()).size());

        // Add 2nd card -> SUCCESS
        mockMvc.perform(post("/addCard")
                        .param("cardName", "Driving License")
                        .param("cardHolder", "Test User")
                        .param("cardNumber", "4444-5555-6666")
                        .param("expiryDate", "2029-05-15")
                        .param("colorTheme", "blue")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/identity"));

        assertEquals(2, cardRepo.findByUserId(testUser.getId()).size());

        // Add 3rd card -> BLOCKED with error=limit_reached
        mockMvc.perform(post("/addCard")
                        .param("cardName", "National ID")
                        .param("cardHolder", "Test User")
                        .param("cardNumber", "7777-8888-9999")
                        .param("expiryDate", "2030-01-01")
                        .param("colorTheme", "pink")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/identity?error=limit_reached"));

        // Verify count remains strictly 2!
        assertEquals(2, cardRepo.findByUserId(testUser.getId()).size(), "Free user must NOT be able to save more than 2 identity cards");

        // View identity page has limitReached=true in model
        mockMvc.perform(get("/digital/identity").session(session))
                .andExpect(status().isOk())
                .andExpect(model().attribute("limitReached", true))
                .andExpect(model().attribute("cardCount", 2));
    }

    @Test
    @DisplayName("Free tier user is strictly limited to 5 Credentials; 6th credential is blocked with error=limit_reached")
    public void testFreeTierCredentialLockerLimitEnforcement() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.FREE);
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);
        session.setAttribute("vaultUnlocked", true);
        session.setAttribute("vault_unlocked", true);

        // Clean up any existing credentials
        credRepo.deleteAll(credRepo.findByUserId(testUser.getId()));

        // Add 5 credentials
        for (int i = 1; i <= 5; i++) {
            mockMvc.perform(post("/addSecret")
                            .param("title", "Key " + i)
                            .param("username", "user" + i)
                            .param("secretValue", "secret_" + i)
                            .param("category", "API")
                            .session(session))
                    .andExpect(status().is3xxRedirection())
                    .andExpect(redirectedUrl("/digital/secrets"));
        }

        assertEquals(5, credRepo.findByUserId(testUser.getId()).size());

        // Add 6th credential -> BLOCKED with error=limit_reached
        mockMvc.perform(post("/addSecret")
                        .param("title", "Key 6")
                        .param("username", "user6")
                        .param("secretValue", "secret_6")
                        .param("category", "API")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/secrets?error=limit_reached"));

        // Verify count remains strictly 5!
        assertEquals(5, credRepo.findByUserId(testUser.getId()).size(), "Free user must NOT be able to save more than 5 credentials");

        // View secrets page has limitReached=true in model
        mockMvc.perform(get("/digital/secrets").session(session))
                .andExpect(status().isOk())
                .andExpect(model().attribute("limitReached", true))
                .andExpect(model().attribute("secretCount", 5));
    }

    @Test
    @DisplayName("Commander tier user has unlimited Identity Cards and Credentials")
    public void testCommanderUnlimitedAccess() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.COMMANDER);
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);
        session.setAttribute("vaultUnlocked", true);
        session.setAttribute("vault_unlocked", true);

        // Clean up
        cardRepo.deleteAll(cardRepo.findByUserId(testUser.getId()));

        // Add 2 cards
        for (int i = 1; i <= 2; i++) {
            IdentityCard ic = new IdentityCard();
            ic.setCardName("ID " + i);
            ic.setCardHolder("Commander");
            ic.setCardNumber("1234-5678-901" + i);
            ic.setExpiryDate("2030-01-01");
            ic.setColorTheme("gold");
            ic.setUser(testUser);
            cardRepo.save(ic);
        }

        // Add 3rd card -> Allowed for Commander
        mockMvc.perform(post("/addCard")
                        .param("cardName", "Commander Extra Card")
                        .param("cardHolder", "Commander User")
                        .param("cardNumber", "9999-8888-7777")
                        .param("expiryDate", "2032-01-01")
                        .param("colorTheme", "gold")
                        .session(session))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital/identity"));

        assertEquals(3, cardRepo.findByUserId(testUser.getId()).size());

        mockMvc.perform(get("/digital/identity").session(session))
                .andExpect(status().isOk())
                .andExpect(model().attribute("limitReached", false))
                .andExpect(model().attribute("isPaidCommander", true));
    }
}
