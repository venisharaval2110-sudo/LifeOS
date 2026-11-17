package com.example.life;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class DeadmanSwitchSubscriptionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private LegacyProtocolService legacyProtocolService;

    private User testUser;
    private MockHttpSession session;

    private static final String EXPECTED_SUBSCRIPTION_ERROR = 
            "You do not have an active subscription to use this feature. Please subscribe to use this functionality.";

    @BeforeEach
    public void setup() {
        testUser = userRepo.findByEmail("deadman_sub_test@example.com");
        if (testUser == null) {
            testUser = new User();
            testUser.setEmail("deadman_sub_test@example.com");
            testUser.setFirstName("Deadman");
            testUser.setLastName("Tester");
            testUser.setRole("ROLE_USER");
            testUser.setSubscriptionTier(SubscriptionTier.FREE);
            testUser.setTrialExpirationDate(LocalDateTime.now().minusDays(1)); // Expired trial
            testUser.setActive(true);
            testUser.setPassword(passwordEncoder.encode("Password123!"));
            testUser.setVaultPassword("VaultSecret123!");
            testUser.setHeirEmail("nominee@example.com");
            testUser = userRepo.save(testUser);
        } else {
            testUser.setSubscriptionTier(SubscriptionTier.FREE);
            testUser.setTrialExpirationDate(LocalDateTime.now().minusDays(1));
            testUser.setFailsafeEnabled(false);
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
    }

    @Test
    @DisplayName("Unsubscribed / expired trial user attempting to arm Dead Man's Switch is blocked with 403 and Gujarati error")
    public void testUnsubscribedUserCannotArmDeadmanSwitch() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.FREE);
        testUser.setTrialExpirationDate(LocalDateTime.now().minusDays(2));
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);

        mockMvc.perform(post("/api/vault/deadman-config")
                .session(session)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("failsafeEnabled", "true")
                .param("heirEmail", "heir@example.com")
                .param("triggerDays", "90"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.subscriptionRequired").value(true))
                .andExpect(jsonPath("$.error").value(EXPECTED_SUBSCRIPTION_ERROR));

        User refreshed = userRepo.findById(testUser.getId()).orElseThrow();
        assertFalse(refreshed.isFailsafeEnabled(), "Dead Man's Switch must remain disarmed in the database");
    }

    @Test
    @DisplayName("Unsubscribed / expired trial user attempting Dead Man's Switch test trigger is blocked with 403 and Gujarati error")
    public void testUnsubscribedUserCannotTriggerDeadmanTest() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.FREE);
        testUser.setTrialExpirationDate(LocalDateTime.now().minusDays(2));
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);

        mockMvc.perform(post("/api/vault/deadman-test")
                .session(session)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("heirEmail", "heir@example.com"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.subscriptionRequired").value(true))
                .andExpect(jsonPath("$.error").value(EXPECTED_SUBSCRIPTION_ERROR));
    }

    @Test
    @DisplayName("Subscribed Commander user can successfully arm Dead Man's Switch")
    public void testSubscribedCommanderUserCanArmDeadmanSwitch() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.COMMANDER);
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);

        mockMvc.perform(post("/api/vault/deadman-config")
                .session(session)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("failsafeEnabled", "true")
                .param("heirEmail", "verified_heir@example.com")
                .param("triggerDays", "90"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.status").value("ARMED"));

        User refreshed = userRepo.findById(testUser.getId()).orElseThrow();
        assertTrue(refreshed.isFailsafeEnabled(), "Dead Man's Switch must be ARMED for Commander subscriber");
        assertEquals("verified_heir@example.com", refreshed.getHeirEmail());
    }

    @Test
    @DisplayName("LegacyProtocolService throws IllegalStateException for unsubscribed user test email")
    public void testLegacyProtocolServiceRejectsUnsubscribedUser() {
        testUser.setSubscriptionTier(SubscriptionTier.FREE);
        testUser.setTrialExpirationDate(LocalDateTime.now().minusDays(5));
        testUser = userRepo.save(testUser);

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> {
            legacyProtocolService.sendTestLegacyEmail(testUser, "heir@example.com");
        });
        assertEquals(EXPECTED_SUBSCRIPTION_ERROR, ex.getMessage());
    }

    @Test
    @DisplayName("Free tier user even with active 7-day registration trial is strictly blocked from Dead Man's Switch")
    public void testFreeTierUserWithTrialCannotArmDeadmanSwitch() throws Exception {
        testUser.setSubscriptionTier(SubscriptionTier.FREE);
        testUser.setTrialExpirationDate(LocalDateTime.now().plusDays(7)); // New user trial
        testUser = userRepo.save(testUser);
        session.setAttribute("loggedInUser", testUser);

        // Attempting to arm switch via API
        mockMvc.perform(post("/api/vault/deadman-config")
                        .session(session)
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("failsafeEnabled", "true")
                        .param("heirEmail", "heir@example.com")
                        .param("triggerDays", "90"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.subscriptionRequired").value(true))
                .andExpect(jsonPath("$.error").value(EXPECTED_SUBSCRIPTION_ERROR));

        User refreshed = userRepo.findById(testUser.getId()).orElseThrow();
        assertFalse(refreshed.isFailsafeEnabled(), "Dead Man's Switch must remain disarmed in DB for Free user");

        // Visiting dashboard has hasDeadmanAccess=false in model
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/dashboard").session(session))
                .andExpect(status().isOk())
                .andExpect(model().attribute("hasDeadmanAccess", false));
    }
}
