package com.example.life;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Collections;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@AutoConfigureMockMvc
public class AdminTemplateTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private PasswordResetRequestRepository resetRepo;

    @Autowired
    private org.springframework.security.crypto.password.PasswordEncoder passwordEncoder;

    @Test
    public void testAdminPageRendersSuccessfully() throws Exception {
        User admin = userRepo.findByEmail("admin@example.com");
        if (admin == null) {
            admin = new User();
            admin.setEmail("admin@example.com");
            admin.setFirstName("Admin");
            admin.setLastName("User");
            admin.setRole("ROLE_ADMIN");
            admin.setActive(true);
            admin.setPassword("password");
            userRepo.save(admin);
        }

        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(admin.getEmail(), "password",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );

        var res = mockMvc.perform(get("/admin")
                .sessionAttr("SPRING_SECURITY_CONTEXT", securityContext)
                .sessionAttr("adminUnlocked", true)
                .sessionAttr("loggedInUser", admin))
                .andExpect(status().isOk())
                .andExpect(view().name("admin"))
                .andExpect(content().string(containsString("SECURITY MATRIX")))
                .andExpect(content().string(containsString("threatFilterToggle")))
                .andExpect(content().string(containsString("logContainer")));
    }

    @Test
    public void testApproveResetGeneratesComplex8CharPasswordAndBcryptHashes() throws Exception {
        String testEmail = "complex_pw_user@example.com";
        User testUser = userRepo.findByEmail(testEmail);
        if (testUser == null) {
            testUser = new User();
            testUser.setEmail(testEmail);
        }
        testUser.setPassword(passwordEncoder.encode("oldPassword123"));
        testUser.setRole("ROLE_USER");
        testUser.setActive(true);
        testUser.setResetRequested(true);
        userRepo.save(testUser);

        PasswordResetRequest req = new PasswordResetRequest(testEmail, "PENDING");
        resetRepo.save(req);

        User admin = userRepo.findByEmail("admin@example.com");
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(admin.getEmail(), "password",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );

        var result = mockMvc.perform(post("/api/admin/approve-reset/" + testEmail)
                .sessionAttr("SPRING_SECURITY_CONTEXT", securityContext)
                .sessionAttr("adminUnlocked", true)
                .sessionAttr("loggedInUser", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"))
                .andExpect(jsonPath("$.tempPassword").isString())
                .andExpect(jsonPath("$.temporaryKey").isString())
                .andReturn();

        String responseJson = result.getResponse().getContentAsString();
        com.fasterxml.jackson.databind.ObjectMapper mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        var map = mapper.readValue(responseJson, java.util.Map.class);
        String tempPassword = (String) map.get("tempPassword");

        assertNotNull(tempPassword);
        assertEquals(8, tempPassword.length(), "Generated complex password must be exactly 8 characters");

        // Verify inclusion of uppercase, lowercase, digit, and special character
        assertTrue(tempPassword.matches(".*[A-Z].*"), "Must contain at least 1 uppercase letter");
        assertTrue(tempPassword.matches(".*[a-z].*"), "Must contain at least 1 lowercase letter");
        assertTrue(tempPassword.matches(".*[0-9].*"), "Must contain at least 1 digit");
        assertTrue(tempPassword.matches(".*[!@#$%&*].*"), "Must contain at least 1 special character");

        // Verify it satisfies backend password policy regex
        assertTrue(tempPassword.matches("^(?=.*[a-z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{6,}$"), 
                   "Must satisfy backend regex policy");

        User updatedUser = userRepo.findByEmail(testEmail);
        assertNotNull(updatedUser);
        assertFalse(updatedUser.isResetRequested());
        assertTrue(passwordEncoder.matches(tempPassword, updatedUser.getPassword()), 
                   "User password should be BCrypt hashed version of the complex password");

        var updatedRequests = resetRepo.findByEmailOrderByRequestedAtDesc(testEmail);
        assertFalse(updatedRequests.isEmpty());
        assertEquals("APPROVED", updatedRequests.get(0).getStatus());
        assertEquals(tempPassword, updatedRequests.get(0).getTemporaryKey());
    }

    @Test
    public void testCheckResetStatusReturnsDynamicKeyOnceAndWipesOnSubsequentCheck() throws Exception {
        String userEmail = "single_view_test@example.com";
        User user = userRepo.findByEmail(userEmail);
        if (user == null) {
            user = new User();
            user.setEmail(userEmail);
            user.setPassword(passwordEncoder.encode("secretPassword123"));
            user.setRole("ROLE_USER");
            user.setActive(true);
            userRepo.save(user);
        }

        User admin = userRepo.findByEmail("admin@example.com");
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(admin.getEmail(), "password",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );

        // 1. Submit reset request
        mockMvc.perform(post("/api/auth/request-reset")
                .contentType("application/json")
                .content("{\"email\":\"" + userEmail + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        // 2. Admin approves reset
        var approveResult = mockMvc.perform(post("/api/admin/approve-reset/" + userEmail)
                .sessionAttr("SPRING_SECURITY_CONTEXT", securityContext)
                .sessionAttr("adminUnlocked", true)
                .sessionAttr("loggedInUser", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        String responseBody = approveResult.getResponse().getContentAsString();
        String generatedKey = new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(responseBody).get("temporaryKey").asText();
        assertNotNull(generatedKey);
        assertFalse(generatedKey.isEmpty());
        assertNotEquals("0000", generatedKey);

        // 3. First query to /api/auth/reset-status must return APPROVED with dynamic temporaryKey
        mockMvc.perform(get("/api/auth/reset-status")
                .param("email", userEmail))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.temporaryKey").value(generatedKey))
                .andExpect(jsonPath("$.message").value(containsString(generatedKey)));

        // 4. Second query to /api/auth/reset-status must return COMPLETED with no temporaryKey (single-view security)
        mockMvc.perform(get("/api/auth/reset-status")
                .param("email", userEmail))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.temporaryKey").doesNotExist());

        // 5. Verify database entity status is COMPLETED and temporaryKey is null
        var reqs = resetRepo.findByEmailOrderByRequestedAtDesc(userEmail);
        assertFalse(reqs.isEmpty());
        assertEquals("COMPLETED", reqs.get(0).getStatus());
        assertNull(reqs.get(0).getTemporaryKey());
    }

    @Test
    public void testGenerateComplexPasswordCryptographicStrengthAndPolicyCompliance() {
        for (int i = 0; i < 50; i++) {
            String pwd = AdminController.generateComplexPassword();
            assertEquals(8, pwd.length());
            assertTrue(pwd.matches(".*[A-Z].*"), "Missing uppercase: " + pwd);
            assertTrue(pwd.matches(".*[a-z].*"), "Missing lowercase: " + pwd);
            assertTrue(pwd.matches(".*[0-9].*"), "Missing digit: " + pwd);
            assertTrue(pwd.matches(".*[!@#$%&*].*"), "Missing special char: " + pwd);
            assertTrue(pwd.matches("^(?=.*[a-z])(?=.*\\d)(?=.*[^A-Za-z0-9]).{6,}$"));
        }
    }

    @Test
    public void testAdminPageRendersPendingAndApprovedBadges() throws Exception {
        String pendingEmail = "pending_req_ui@example.com";
        User pUser = userRepo.findByEmail(pendingEmail);
        if (pUser == null) {
            pUser = new User();
            pUser.setEmail(pendingEmail);
            pUser.setPassword(passwordEncoder.encode("secret"));
            pUser.setRole("ROLE_USER");
            pUser.setActive(true);
            userRepo.save(pUser);
        }
        PasswordResetRequest pReq = new PasswordResetRequest(pendingEmail, "PENDING");
        resetRepo.save(pReq);

        String approvedEmail = "approved_req_ui@example.com";
        User aUser = userRepo.findByEmail(approvedEmail);
        if (aUser == null) {
            aUser = new User();
            aUser.setEmail(approvedEmail);
            aUser.setPassword(passwordEncoder.encode("secret"));
            aUser.setRole("ROLE_USER");
            aUser.setActive(true);
            userRepo.save(aUser);
        }
        PasswordResetRequest aReq = new PasswordResetRequest(approvedEmail, "APPROVED");
        resetRepo.save(aReq);

        User admin = userRepo.findByEmail("admin@example.com");
        SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
        securityContext.setAuthentication(
            new UsernamePasswordAuthenticationToken(admin.getEmail(), "password",
                Collections.singletonList(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );

        mockMvc.perform(get("/admin")
                .sessionAttr("SPRING_SECURITY_CONTEXT", securityContext)
                .sessionAttr("adminUnlocked", true)
                .sessionAttr("loggedInUser", admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("(sets a secure 8-character temporary key)")))
                .andExpect(content().string(containsString("Approve")))
                .andExpect(content().string(containsString("APPROVED")));
    }
}
