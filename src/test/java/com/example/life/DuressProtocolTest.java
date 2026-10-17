package com.example.life;

import org.junit.jupiter.api.BeforeEach;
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

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class DuressProtocolTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private SecurityLogRepository logRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User testUser;

    @BeforeEach
    public void setup() {
        testUser = userRepo.findByEmail("duress_tester@example.com");
        if (testUser == null) {
            testUser = new User();
            testUser.setEmail("duress_tester@example.com");
        }
        testUser.setPassword(passwordEncoder.encode("RealVaultPass999"));
        testUser.setVaultPassword("RealVaultPass999");
        testUser.setFirstName("Duress");
        testUser.setLastName("Operator");
        testUser.setRole("ROLE_USER");
        testUser.setActive(true);
        testUser.setLocked(false);
        testUser.setCustomDuressKeyHash(null);
        testUser = userRepo.save(testUser);
    }

    private MockHttpSession createAuthSession(User user) {
        MockHttpSession session = new MockHttpSession();
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
            new UsernamePasswordAuthenticationToken(user.getEmail(), "password",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER")))
        );
        session.setAttribute("SPRING_SECURITY_CONTEXT", context);
        session.setAttribute("loggedInUser", user);
        return session;
    }

    @Test
    public void testUniversalFallbackRepeatingDigitsDuress() throws Exception {
        MockHttpSession session = createAuthSession(testUser);

        // Test 7777 (any 4 repeating digits)
        mockMvc.perform(post("/api/vault/verify-password")
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"7777\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertEquals(true, session.getAttribute("vault_unlocked"));
        assertEquals(true, session.getAttribute("isFakeVault"));

        List<SecurityLog> logs = logRepo.findAll();
        boolean hasCritLog = logs.stream().anyMatch(l -> 
            "CRIT".equalsIgnoreCase(l.getLogType()) && 
            l.getEvent() != null && 
            l.getEvent().contains("Duress Protocol") &&
            testUser.getEmail().equals(l.getUser() != null ? l.getUser().getEmail() : ""));
        assertTrue(hasCritLog, "Expected a CRITICAL Security Matrix alert log for duress activation");
    }

    @Test
    public void testUniversalFallback0000Duress() throws Exception {
        MockHttpSession session = createAuthSession(testUser);

        // Test 0000
        mockMvc.perform(post("/api/vault/verify-password")
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"0000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertEquals(true, session.getAttribute("vault_unlocked"));
        assertEquals(true, session.getAttribute("isFakeVault"));
    }

    @Test
    public void testCustomStealthKeyConfigurationAndUnlock() throws Exception {
        MockHttpSession session = createAuthSession(testUser);

        String stealthKey = "MyCustomStealthSeed!@#Complex987";

        // Save custom stealth key via /api/user/telemetry-seed
        mockMvc.perform(post("/api/user/telemetry-seed")
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"telemetrySeed\":\"" + stealthKey + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        User updatedUser = userRepo.findById(testUser.getId()).orElseThrow();
        assertNotNull(updatedUser.getCustomDuressKeyHash());
        assertTrue(passwordEncoder.matches(stealthKey, updatedUser.getCustomDuressKeyHash()));

        // Update session with updated user
        session.setAttribute("loggedInUser", updatedUser);

        // Unlock vault using custom stealth key
        mockMvc.perform(post("/api/vault/verify-password")
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"" + stealthKey + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertEquals(true, session.getAttribute("vault_unlocked"));
        assertEquals(true, session.getAttribute("isFakeVault"));
    }

    @Test
    public void testNormalLegitimateUnlock() throws Exception {
        MockHttpSession session = createAuthSession(testUser);

        // Normal legitimate password unlock
        mockMvc.perform(post("/api/vault/verify-password")
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"RealVaultPass999\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        assertEquals(true, session.getAttribute("vault_unlocked"));
        assertEquals(false, session.getAttribute("isFakeVault"));
    }

    @Test
    public void testInvalidPasswordUnlock() throws Exception {
        MockHttpSession session = createAuthSession(testUser);

        // Invalid non-matching password
        mockMvc.perform(post("/api/vault/verify-password")
                .session(session)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"WrongPassword123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false));

        assertNull(session.getAttribute("vault_unlocked"));
    }

    @Test
    public void testFormUnlockVaultWithRepeatingDigits() throws Exception {
        MockHttpSession session = createAuthSession(testUser);

        // Unlock via form submission /unlockVault
        mockMvc.perform(post("/unlockVault")
                .session(session)
                .param("securityPin", "3333"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital"));

        assertEquals(true, session.getAttribute("vault_unlocked"));
        assertEquals(true, session.getAttribute("isFakeVault"));
    }
}
