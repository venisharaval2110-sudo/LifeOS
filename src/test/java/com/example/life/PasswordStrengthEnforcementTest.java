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

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class PasswordStrengthEnforcementTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User adminUser;
    private MockHttpSession adminSession;

    private User regularUser;
    private MockHttpSession regularSession;

    @BeforeEach
    public void setup() {
        String adminEmail = "venisha_test_admin@lifesync.io";
        adminUser = userRepository.findByEmail(adminEmail);
        if (adminUser == null) {
            adminUser = new User();
            adminUser.setEmail(adminEmail);
            adminUser.setName("Venisha Admin");
            adminUser.setRole("ROLE_ADMIN");
            adminUser.setSubscriptionTier(SubscriptionTier.PRO_COMMANDER);
            adminUser.setPassword(passwordEncoder.encode("MV2115@r"));
            adminUser.setVaultPassword("MV2115@r");
            adminUser.setAdminPassword(passwordEncoder.encode("MV2115@r"));
            adminUser = userRepository.save(adminUser);
        } else {
            adminUser.setRole("ROLE_ADMIN");
            adminUser.setSubscriptionTier(SubscriptionTier.PRO_COMMANDER);
            adminUser.setPassword(passwordEncoder.encode("MV2115@r"));
            adminUser.setVaultPassword("MV2115@r");
            adminUser.setAdminPassword(passwordEncoder.encode("MV2115@r"));
            adminUser = userRepository.save(adminUser);
        }

        adminSession = new MockHttpSession();
        adminSession.setAttribute("loggedInUser", adminUser);

        SecurityContext adminSecCtx = SecurityContextHolder.createEmptyContext();
        adminSecCtx.setAuthentication(new UsernamePasswordAuthenticationToken(
                adminEmail, null, Collections.singletonList(new SimpleGrantedAuthority("ROLE_ADMIN"))
        ));
        adminSession.setAttribute("SPRING_SECURITY_CONTEXT", adminSecCtx);

        String regEmail = "regular_test_user@lifesync.io";
        regularUser = userRepository.findByEmail(regEmail);
        if (regularUser == null) {
            regularUser = new User();
            regularUser.setEmail(regEmail);
            regularUser.setName("Regular User");
            regularUser.setRole("ROLE_USER");
            regularUser.setSubscriptionTier(SubscriptionTier.FREE_OPERATOR);
            regularUser.setPassword(passwordEncoder.encode("MV2115@r"));
            regularUser.setVaultPassword("MV2115@r");
            regularUser = userRepository.save(regularUser);
        }

        regularSession = new MockHttpSession();
        regularSession.setAttribute("loggedInUser", regularUser);
        SecurityContext regSecCtx = SecurityContextHolder.createEmptyContext();
        regSecCtx.setAuthentication(new UsernamePasswordAuthenticationToken(
                regEmail, null, Collections.singletonList(new SimpleGrantedAuthority("ROLE_USER"))
        ));
        regularSession.setAttribute("SPRING_SECURITY_CONTEXT", regSecCtx);
    }

    @Test
    @DisplayName("PasswordSecurityUtil: Verify weak passwords are systematically rejected")
    public void testWeakPasswordsRejected() {
        assertFalse(PasswordSecurityUtil.isStrongOrUltraStrong(null));
        assertFalse(PasswordSecurityUtil.isStrongOrUltraStrong(""));
        assertFalse(PasswordSecurityUtil.isStrongOrUltraStrong("   "));
        assertFalse(PasswordSecurityUtil.isStrongOrUltraStrong("123"));
        assertFalse(PasswordSecurityUtil.isStrongOrUltraStrong("12345"));
        assertFalse(PasswordSecurityUtil.isStrongOrUltraStrong("12345678"));
        assertFalse(PasswordSecurityUtil.isStrongOrUltraStrong("password"));
        assertFalse(PasswordSecurityUtil.isStrongOrUltraStrong("abc12345")); // lacking special char & uppercase
        assertFalse(PasswordSecurityUtil.isStrongOrUltraStrong("short!"));
    }

    @Test
    @DisplayName("PasswordSecurityUtil: Verify Strong and Ultra Strong passwords are accepted")
    public void testStrongPasswordsAccepted() {
        assertTrue(PasswordSecurityUtil.isStrongOrUltraStrong("abc1@d")); // >=6 with lower, digit, special
        assertTrue(PasswordSecurityUtil.isStrongOrUltraStrong("MV2115@r")); // Real user password
        assertTrue(PasswordSecurityUtil.isStrongOrUltraStrong("RealVaultPass999")); // Test suite passphrase
        assertTrue(PasswordSecurityUtil.isStrongOrUltraStrong("SuperSecretPassword99#"));
        assertTrue(PasswordSecurityUtil.isStrongOrUltraStrong("P@ssw0rd2026"));
    }

    @Test
    @DisplayName("Vault Unlock: Deny unlock when legitimate password is weak")
    public void testVaultUnlockDeniesWeakPassword() throws Exception {
        // Temporarily assign a weak password to test user
        regularUser.setVaultPassword("123456");
        userRepository.save(regularUser);
        regularSession.setAttribute("loggedInUser", regularUser);

        // VaultController /api/vault/unlock
        mockMvc.perform(post("/api/vault/unlock")
                        .with(csrf())
                        .session(regularSession)
                        .param("password", "123456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault?error=weak_password"));

        // MainController /api/vault/verify-password
        mockMvc.perform(post("/api/vault/verify-password")
                        .with(csrf())
                        .session(regularSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"123456\",\"pin\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("WEAK_PASSWORD"));

        // Restore strong password
        regularUser.setVaultPassword("MV2115@r");
        userRepository.save(regularUser);
    }

    @Test
    @DisplayName("Vault Unlock: Grant unlock when password is Strong or Ultra Strong")
    public void testVaultUnlockAllowsStrongPassword() throws Exception {
        regularUser.setVaultPassword("MV2115@r");
        userRepository.save(regularUser);
        regularSession.setAttribute("loggedInUser", regularUser);

        mockMvc.perform(post("/api/vault/unlock")
                        .with(csrf())
                        .session(regularSession)
                        .param("password", "MV2115@r"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-vault-dashboard"));

        mockMvc.perform(post("/api/vault/verify-password")
                        .with(csrf())
                        .session(regularSession)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"MV2115@r\",\"pin\":\"MV2115@r\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    @DisplayName("Admin Unlock: Deny unlock when admin password is weak")
    public void testAdminUnlockDeniesWeakPassword() throws Exception {
        // Set weak admin password
        adminUser.setAdminPassword(passwordEncoder.encode("123456"));
        userRepository.save(adminUser);
        adminSession.setAttribute("loggedInUser", adminUser);

        mockMvc.perform(post("/admin/unlock")
                        .with(csrf())
                        .session(adminSession)
                        .param("adminPin", "123456"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/lock?error=weak_password"));

        // Restore strong admin password
        adminUser.setAdminPassword(passwordEncoder.encode("MV2115@r"));
        userRepository.save(adminUser);
    }

    @Test
    @DisplayName("Admin Unlock: Grant unlock when admin password is Strong or Ultra Strong")
    public void testAdminUnlockAllowsStrongPassword() throws Exception {
        adminUser.setAdminPassword(passwordEncoder.encode("MV2115@r"));
        userRepository.save(adminUser);
        adminSession.setAttribute("loggedInUser", adminUser);

        mockMvc.perform(post("/admin/unlock")
                        .with(csrf())
                        .session(adminSession)
                        .param("adminPin", "MV2115@r"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));
    }

    @Test
    @DisplayName("Profile Update: Reject saving weak vault or admin passwords")
    public void testProfileUpdateRejectsWeakPasswords() throws Exception {
        // Try to update vault password to weak value
        mockMvc.perform(post("/updateProfile")
                        .with(csrf())
                        .session(adminSession)
                        .param("firstName", "Venisha")
                        .param("lastName", "Admin")
                        .param("jobTitle", "Architect")
                        .param("newPassword", "weak123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard?error=weak_password"));

        // Try to update admin password to weak value
        mockMvc.perform(post("/updateProfile")
                        .with(csrf())
                        .session(adminSession)
                        .param("firstName", "Venisha")
                        .param("lastName", "Admin")
                        .param("jobTitle", "Architect")
                        .param("adminPassword", "admin12"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard?error=weak_password"));

        // Verify password in DB was NOT changed to the weak value
        User checkUser = userRepository.findByEmail(adminUser.getEmail());
        assertEquals("MV2115@r", checkUser.getVaultPassword());
    }
}
