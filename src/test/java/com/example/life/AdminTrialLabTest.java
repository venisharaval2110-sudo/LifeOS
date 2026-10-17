package com.example.life;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class AdminTrialLabTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private TrialSimulationOverrideRepository overrideRepo;

    @Autowired
    private TrialOverrideService trialOverrideService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User adminUser;
    private User testUserA;
    private User testUserB;

    private MockHttpSession adminSession;
    private MockHttpSession userASession;
    private MockHttpSession userBSession;

    @BeforeEach
    public void setup() {
        trialOverrideService.setLabEnabled(true);

        // 1. Setup Admin User
        adminUser = userRepo.findByEmail("lab_admin@example.com");
        if (adminUser == null) {
            adminUser = new User();
            adminUser.setEmail("lab_admin@example.com");
            adminUser.setFirstName("Lab");
            adminUser.setLastName("Admin");
            adminUser.setRole("ROLE_ADMIN");
            adminUser.setSubscriptionTier(SubscriptionTier.PRO_COMMANDER);
            adminUser.setActive(true);
            adminUser.setPassword(passwordEncoder.encode("AdminPass123!"));
            adminUser = userRepo.save(adminUser);
        }

        SecurityContext adminContext = SecurityContextHolder.createEmptyContext();
        adminContext.setAuthentication(
                new UsernamePasswordAuthenticationToken(adminUser.getEmail(), "AdminPass123!",
                        Collections.singletonList(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );
        adminSession = new MockHttpSession();
        adminSession.setAttribute("SPRING_SECURITY_CONTEXT", adminContext);
        adminSession.setAttribute("loggedInUser", adminUser);
        adminSession.setAttribute("adminUnlocked", true);

        // 2. Setup Test User A (with active 7-day trial)
        testUserA = userRepo.findByEmail("lab_user_a@example.com");
        if (testUserA == null) {
            testUserA = new User();
            testUserA.setEmail("lab_user_a@example.com");
            testUserA.setFirstName("User");
            testUserA.setLastName("Alpha");
            testUserA.setRole("ROLE_USER");
            testUserA.setSubscriptionTier(SubscriptionTier.FREE);
            testUserA.setTrialExpirationDate(LocalDateTime.now().plusDays(6));
            testUserA.setActive(true);
            testUserA.setPassword(passwordEncoder.encode("Pass123!"));
            testUserA.setVaultPassword("VaultPass123!");
            testUserA = userRepo.save(testUserA);
        } else {
            testUserA.setSubscriptionTier(SubscriptionTier.FREE);
            testUserA.setTrialExpirationDate(LocalDateTime.now().plusDays(6));
            testUserA = userRepo.save(testUserA);
        }

        SecurityContext userAContext = SecurityContextHolder.createEmptyContext();
        userAContext.setAuthentication(
                new UsernamePasswordAuthenticationToken(testUserA.getEmail(), "Pass123!",
                        Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER")))
        );
        userASession = new MockHttpSession();
        userASession.setAttribute("SPRING_SECURITY_CONTEXT", userAContext);
        userASession.setAttribute("loggedInUser", testUserA);
        userASession.setAttribute("vault_unlocked", true);

        // 3. Setup Test User B (with active 7-day trial)
        testUserB = userRepo.findByEmail("lab_user_b@example.com");
        if (testUserB == null) {
            testUserB = new User();
            testUserB.setEmail("lab_user_b@example.com");
            testUserB.setFirstName("User");
            testUserB.setLastName("Beta");
            testUserB.setRole("ROLE_USER");
            testUserB.setSubscriptionTier(SubscriptionTier.FREE);
            testUserB.setTrialExpirationDate(LocalDateTime.now().plusDays(5));
            testUserB.setActive(true);
            testUserB.setPassword(passwordEncoder.encode("Pass123!"));
            testUserB = userRepo.save(testUserB);
        } else {
            testUserB.setSubscriptionTier(SubscriptionTier.FREE);
            testUserB.setTrialExpirationDate(LocalDateTime.now().plusDays(5));
            testUserB = userRepo.save(testUserB);
        }

        SecurityContext userBContext = SecurityContextHolder.createEmptyContext();
        userBContext.setAuthentication(
                new UsernamePasswordAuthenticationToken(testUserB.getEmail(), "Pass123!",
                        Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER")))
        );
        userBSession = new MockHttpSession();
        userBSession.setAttribute("SPRING_SECURITY_CONTEXT", userBContext);
        userBSession.setAttribute("loggedInUser", testUserB);
        userBSession.setAttribute("vault_unlocked", true);

        // Reset any existing simulations for clean state
        trialOverrideService.resetSimulation(testUserA.getId(), "SETUP_CLEANUP");
        trialOverrideService.resetSimulation(testUserB.getId(), "SETUP_CLEANUP");
    }

    @AfterEach
    public void cleanup() {
        trialOverrideService.setLabEnabled(true);
        if (testUserA != null) {
            try {
                trialOverrideService.resetSimulation(testUserA.getId(), "TEARDOWN");
            } catch (Exception ignored) {}
        }
        if (testUserB != null) {
            try {
                trialOverrideService.resetSimulation(testUserB.getId(), "TEARDOWN");
            } catch (Exception ignored) {}
        }
    }

    @Test
    @DisplayName("Security Gate: Non-admin users and unauthenticated requests are blocked from Trial Lab")
    public void testTrialLabAccessControl() throws Exception {
        // 1. Unauthenticated request redirects to login
        mockMvc.perform(get("/admin/trial-lab"))
                .andExpect(status().is3xxRedirection());

        // 2. Regular user (ROLE_USER) is denied access with 403 Forbidden by SecurityConfig
        mockMvc.perform(get("/admin/trial-lab").session(userASession))
                .andExpect(status().isForbidden());

        // 3. Admin user without PIN unlock in session is redirected to PIN unlock screen
        MockHttpSession lockedAdminSession = new MockHttpSession();
        lockedAdminSession.setAttribute("SPRING_SECURITY_CONTEXT", adminSession.getAttribute("SPRING_SECURITY_CONTEXT"));
        lockedAdminSession.setAttribute("loggedInUser", adminUser);
        // Notice: no "adminUnlocked" attribute

        mockMvc.perform(get("/admin/trial-lab").session(lockedAdminSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/lock"));

        // 4. Authenticated and unlocked Admin gains full access (HTTP 200)
        mockMvc.perform(get("/admin/trial-lab").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(view().name("admin_trial_lab"))
                .andExpect(model().attributeExists("allUsers"))
                .andExpect(model().attribute("labEnabled", true));
    }

    @Test
    @DisplayName("Decoupled Simulation: Activating simulation updates runtime state with ZERO DB modification")
    public void testSimulationActivationZeroDbChanges() throws Exception {
        LocalDateTime originalExpDate = testUserA.getTrialExpirationDate();
        SubscriptionTier originalTier = testUserA.getSubscriptionTier();
        assertNotNull(originalExpDate);
        assertTrue(testUserA.isTrialActive(), "Real trial must be active before test");

        // Admin triggers simulation
        mockMvc.perform(post("/admin/trial-lab/simulate")
                .param("userId", testUserA.getId().toString())
                .param("reason", "QA test trial expiration")
                .session(adminSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/trial-lab?userId=" + testUserA.getId() + "&simulated=true"));

        // Verify in DB that users table record was NOT modified
        User reloadedUser = userRepo.findById(testUserA.getId()).orElseThrow();
        assertEquals(originalExpDate.truncatedTo(java.time.temporal.ChronoUnit.SECONDS),
                reloadedUser.getTrialExpirationDate().truncatedTo(java.time.temporal.ChronoUnit.SECONDS),
                "CRITICAL: User's real trialExpirationDate column in DB MUST NOT be altered!");
        assertEquals(originalTier, reloadedUser.getSubscriptionTier(),
                "CRITICAL: User's real subscriptionTier column in DB MUST NOT be altered!");

        // Verify runtime simulation is active
        assertTrue(trialOverrideService.isTrialExpiredSimulated(testUserA.getId()), "Simulation must be active in service");
        assertTrue(reloadedUser.isTrialSimulationActive(), "isTrialSimulationActive() should be true");
        assertTrue(reloadedUser.isTrialExpired(), "Runtime isTrialExpired() should evaluate to true");
        assertFalse(reloadedUser.isTrialActive(), "Runtime isTrialActive() should evaluate to false");
        assertEquals(0L, reloadedUser.getTrialDaysRemaining(), "Runtime trial days remaining must be 0");
        assertFalse(reloadedUser.hasPremiumAccess(SubscriptionTier.COMMANDER), "Commander access must be false");
        assertFalse(reloadedUser.hasPremiumAccess(SubscriptionTier.PRO_COMMANDER), "Pro Commander access must be false");

        // Verify override record exists in database table
        Optional<TrialSimulationOverride> ovOpt = overrideRepo.findByUserIdAndActiveTrue(testUserA.getId());
        assertTrue(ovOpt.isPresent(), "Active override must exist in trial_simulation_overrides table");
        assertEquals("TRIAL_EXPIRED", ovOpt.get().getOverrideType());
        assertEquals("lab_admin@example.com", ovOpt.get().getActivatedBy());
    }

    @Test
    @DisplayName("Enforcement Verification: Simulated user is strictly blocked from premium endpoints with 403 UPGRADE_REQUIRED")
    public void testSimulatedUserBlockedFromPremiumEndpoints() throws Exception {
        // Activate simulation for User A
        trialOverrideService.activateTrialExpiredSimulation(testUserA.getId(), "lab_admin@example.com", "Endpoint test");

        // 1. Bill Scanner dedicated REST API returns 403 JSON
        MockMultipartFile scanFile = new MockMultipartFile(
                "file", "bill.png", "image/png", "sample dummy bill".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/scanner/bill").file(scanFile).session(userASession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("COMMANDER"));

        // 2. Pocket Lawyer contract library REST API returns 403 JSON
        mockMvc.perform(get("/api/legal/contracts").session(userASession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("PRO_COMMANDER"));

        // 3. Pocket Lawyer gateway UI redirects to subscription with upgrade required
        mockMvc.perform(get("/pocket-lawyer").session(userASession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/subscription?error=upgrade_required&feature=lawyer"));

        // 4. Advanced file audit logs returns 403 JSON
        mockMvc.perform(get("/file-logs").param("fileName", "doc.pdf").session(userASession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"))
                .andExpect(jsonPath("$.requiredTier").value("PRO_COMMANDER"));
    }

    @Test
    @DisplayName("Free Tier Allowance: Simulated user retains full access to permitted free features")
    public void testSimulatedUserFreeFeaturesAllowed() throws Exception {
        // Activate simulation for User A
        trialOverrideService.activateTrialExpiredSimulation(testUserA.getId(), "lab_admin@example.com", "Free features test");

        // Digital Vault home is accessible (Free Operator includes 100MB vault)
        mockMvc.perform(get("/digital-vault").session(userASession))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Restoration: Reset simulation immediately restores user's real database active trial state")
    public void testResetSimulationRestoresRealDatabaseState() throws Exception {
        // 1. Activate simulation first
        trialOverrideService.activateTrialExpiredSimulation(testUserA.getId(), "lab_admin@example.com", "Reset test");
        assertTrue(trialOverrideService.isTrialExpiredSimulated(testUserA.getId()));

        // 2. Admin resets simulation
        mockMvc.perform(post("/admin/trial-lab/reset")
                .param("userId", testUserA.getId().toString())
                .session(adminSession))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/trial-lab?userId=" + testUserA.getId() + "&reset=true"));

        // 3. Verify simulation is deactivated
        assertFalse(trialOverrideService.isTrialExpiredSimulated(testUserA.getId()));
        Optional<TrialSimulationOverride> ovOpt = overrideRepo.findByUserIdAndActiveTrue(testUserA.getId());
        assertFalse(ovOpt.isPresent(), "No active override should remain");

        // 4. Verify user's real trial is immediately active again
        User restoredUser = userRepo.findById(testUserA.getId()).orElseThrow();
        assertTrue(restoredUser.isTrialActive(), "Real trial must be active again");
        assertFalse(restoredUser.isTrialExpired(), "Real trial is not expired");
        assertTrue(restoredUser.hasPremiumAccess(SubscriptionTier.PRO_COMMANDER), "Pro Commander access restored");

        // 5. Pocket Lawyer endpoint is now 200 OK
        mockMvc.perform(get("/api/legal/contracts").session(userASession))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("User Isolation: Simulating User A has ZERO impact on User B")
    public void testUserIsolation() throws Exception {
        // Activate simulation ONLY on User A
        trialOverrideService.activateTrialExpiredSimulation(testUserA.getId(), "lab_admin@example.com", "Isolation test");

        // User A is blocked
        mockMvc.perform(get("/api/legal/contracts").session(userASession))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("UPGRADE_REQUIRED"));

        // User B has active trial and is ALLOWED
        assertTrue(testUserB.isTrialActive(), "User B trial must remain active");
        mockMvc.perform(get("/api/legal/contracts").session(userBSession))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Environment Safety Gate: When disabled, simulation requests are rejected with 403")
    public void testEnvironmentGateDisabled() throws Exception {
        trialOverrideService.setLabEnabled(false);

        // Attempting to activate simulation returns 403 Forbidden
        mockMvc.perform(post("/admin/trial-lab/simulate")
                .param("userId", testUserA.getId().toString())
                .session(adminSession))
                .andExpect(status().isForbidden());

        // GET trial-lab renders disabled notice
        mockMvc.perform(get("/admin/trial-lab").session(adminSession))
                .andExpect(status().isOk())
                .andExpect(model().attribute("labEnabled", false))
                .andExpect(model().attributeExists("error"));

        trialOverrideService.setLabEnabled(true);
    }

    @Test
    @DisplayName("REST API: Status endpoint returns comprehensive live entitlement report across 12 modules")
    public void testEffectiveStatusRestApi() throws Exception {
        mockMvc.perform(get("/api/admin/trial-lab/status/" + testUserA.getId()).session(adminSession))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(testUserA.getId()))
                .andExpect(jsonPath("$.userEmail").value(testUserA.getEmail()))
                .andExpect(jsonPath("$.features").isArray())
                .andExpect(jsonPath("$.features.length()").value(12));
    }
}
