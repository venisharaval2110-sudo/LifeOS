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
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
            testUser.setSubscriptionTier(SubscriptionTier.PRO_COMMANDER);
            testUser.setActive(true);
            testUser.setPassword("SecretPass123!");
            testUser.setVaultPassword("VaultMaster999#");
            userRepo.save(testUser);
        }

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
}
