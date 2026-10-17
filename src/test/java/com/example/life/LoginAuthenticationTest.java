package com.example.life;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
public class LoginAuthenticationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private CustomUserDetailsService customUserDetailsService;

    @Autowired
    private CustomOAuth2UserService customOAuth2UserService;

    @Autowired
    private PasswordResetRequestRepository resetRepo;

    @Autowired
    private SessionRegistry sessionRegistry;

    @Autowired
    private AdminController adminController;

    private User activeUser;
    private User frozenUser;

    @BeforeEach
    public void setupUsers() {
        // Create or update active user
        activeUser = userRepo.findByEmail("active_test@example.com");
        if (activeUser == null) {
            activeUser = new User();
            activeUser.setEmail("active_test@example.com");
        }
        activeUser.setPassword(passwordEncoder.encode("secret123"));
        activeUser.setFirstName("Active");
        activeUser.setLastName("User");
        activeUser.setRole("ROLE_USER");
        activeUser.setActive(true);
        activeUser.setLocked(false);
        activeUser.setResetRequested(false);
        activeUser = userRepo.save(activeUser);

        // Create or update frozen user
        frozenUser = userRepo.findByEmail("frozen_test@example.com");
        if (frozenUser == null) {
            frozenUser = new User();
            frozenUser.setEmail("frozen_test@example.com");
        }
        frozenUser.setPassword(passwordEncoder.encode("secret123"));
        frozenUser.setFirstName("Frozen");
        frozenUser.setLastName("User");
        frozenUser.setRole("ROLE_USER");
        frozenUser.setActive(true);
        frozenUser.setLocked(true); // FROZEN
        frozenUser.setResetRequested(false);
        frozenUser = userRepo.save(frozenUser);
    }

    @Test
    public void testFrozenUserLoginRedirectsToFrozenError() throws Exception {
        mockMvc.perform(post("/login")
                .param("username", "frozen_test@example.com")
                .param("password", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?error=frozen"));
    }

    @Test
    public void testInvalidPasswordLoginRedirectsToInvalidError() throws Exception {
        mockMvc.perform(post("/login")
                .param("username", "active_test@example.com")
                .param("password", "wrongpassword"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/?error=invalid"));
    }

    @Test
    public void testValidCredentialsLoginRedirectsToDashboard() throws Exception {
        mockMvc.perform(post("/login")
                .param("username", "active_test@example.com")
                .param("password", "secret123"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));
    }

    @Test
    public void testLoginPageRendersFrozenErrorMessage() throws Exception {
        mockMvc.perform(get("/").param("error", "frozen"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Account Suspended: Your access has been frozen by the administrator.")));
    }

    @Test
    public void testLandingPageRendersFrozenErrorMessage() throws Exception {
        mockMvc.perform(get("/landing").param("error", "frozen"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Account Suspended: Your access has been frozen by the administrator.")));
    }

    @Test
    public void testLoginPageRendersInvalidCredentialsErrorMessage() throws Exception {
        mockMvc.perform(get("/").param("error", "invalid"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Authentication Failed: Invalid Credentials")));
    }

    @Test
    public void testLandingPageRendersInvalidCredentialsErrorMessage() throws Exception {
        mockMvc.perform(get("/landing").param("error", "invalid"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Authentication Failed: Invalid Credentials")));
    }

    @Test
    public void testLoginPageRendersResetInProgressErrorMessage() throws Exception {
        mockMvc.perform(get("/").param("error", "reset_in_progress"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Security Protocol: Google Auth is temporarily disabled while a decryption key reset is pending or awaiting manual setup.")));
    }

    @Test
    public void testLandingPageRendersResetInProgressErrorMessage() throws Exception {
        mockMvc.perform(get("/landing").param("error", "reset_in_progress"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Security Protocol: Google Auth is temporarily disabled while a decryption key reset is pending or awaiting manual setup.")));
    }

    @Test
    public void testRegisterPageRendersSuccessfully() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("INITIALIZE USER")))
                .andExpect(content().string(containsString("FULL DESIGNATION")))
                .andExpect(content().string(containsString("COMMUNICATION ID")))
                .andExpect(content().string(containsString("SECRET KEY")))
                .andExpect(content().string(containsString("ESTABLISH IDENTITY")))
                .andExpect(content().string(containsString("BACK TO LOGIN")))
                .andExpect(content().string(containsString("password-strength-text")))
                .andExpect(content().string(containsString("submitBtn")));
    }

    @Test
    public void testRegisterPageRendersErrorMessage() throws Exception {
        mockMvc.perform(get("/register").param("error", "email_exists"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Email already registered. Try logging in.")));
    }

    @Test
    public void testRegisterPageRendersWeakPasswordErrorMessage() throws Exception {
        mockMvc.perform(get("/register").param("error", "weak_password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Security Policy: Password must be at least 6 characters and include at least one lowercase letter, one number, and one special character.")));
    }

    @Test
    public void testRegisterUserWithWeakPasswordRejected() throws Exception {
        String email = "weak_pw_test@example.com";
        User existing = userRepo.findByEmail(email);
        if (existing != null) userRepo.delete(existing);

        mockMvc.perform(post("/register")
                .param("email", email)
                .param("password", "weak")
                .param("fullName", "Weak User"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?error=weak_password"));

        assertNull(userRepo.findByEmail(email));
    }

    @Test
    public void testRegisterUserWithWeakPasswordNoSpecialCharRejected() throws Exception {
        String email = "nospecial_test@example.com";
        User existing = userRepo.findByEmail(email);
        if (existing != null) userRepo.delete(existing);

        mockMvc.perform(post("/register")
                .param("email", email)
                .param("password", "secret123")
                .param("fullName", "No Special User"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?error=weak_password"));

        assertNull(userRepo.findByEmail(email));
    }

    @Test
    public void testRegisterUserWithWeakPasswordNoNumberRejected() throws Exception {
        String email = "nonumber_test@example.com";
        User existing = userRepo.findByEmail(email);
        if (existing != null) userRepo.delete(existing);

        mockMvc.perform(post("/register")
                .param("email", email)
                .param("password", "secret!@")
                .param("fullName", "No Number User"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?error=weak_password"));

        assertNull(userRepo.findByEmail(email));
    }

    @Test
    public void testRegisterUserWithStrongPasswordAccepted() throws Exception {
        String email = "strong_pw_test@example.com";
        User existing = userRepo.findByEmail(email);
        if (existing != null) userRepo.delete(existing);

        mockMvc.perform(post("/register")
                .param("email", email)
                .param("password", "secure1@P")
                .param("fullName", "Strong User"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?registered=true"));

        User created = userRepo.findByEmail(email);
        assertNotNull(created);
        assertEquals("Strong User", created.getName());
        assertEquals("secure1@P", created.getVaultPassword());
        assertTrue(passwordEncoder.matches("secure1@P", created.getPassword()));

        userRepo.delete(created);
    }

    @Test
    public void testCustomUserDetailsLockCheck() {
        UserDetails activeDetails = customUserDetailsService.loadUserByUsername("active_test@example.com");
        assertTrue(activeDetails.isAccountNonLocked());

        UserDetails frozenDetails = customUserDetailsService.loadUserByUsername("frozen_test@example.com");
        assertFalse(frozenDetails.isAccountNonLocked());
    }

    @Test
    public void testOAuth2RejectsFrozenUser() {
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("email", "frozen_test@example.com");
        attributes.put("name", "Frozen User");
        OAuth2User mockOAuth2User = new DefaultOAuth2User(
                Collections.emptyList(),
                attributes,
                "email"
        );

        OAuth2AuthenticationException exception = assertThrows(OAuth2AuthenticationException.class, () -> {
            customOAuth2UserService.processOAuth2User(mockOAuth2User);
        });

        assertEquals("account_frozen", exception.getError().getErrorCode());
    }

    @Test
    public void testOAuth2AllowsActiveUser() {
        Map<String, Object> attributes = new HashMap<>();
        attributes.put("email", "active_test@example.com");
        attributes.put("name", "Active User");
        OAuth2User mockOAuth2User = new DefaultOAuth2User(
                Collections.emptyList(),
                attributes,
                "email"
        );

        OAuth2User result = customOAuth2UserService.processOAuth2User(mockOAuth2User);
        assertNotNull(result);
        assertEquals("active_test@example.com", result.getAttribute("email"));
    }

    @Test
    public void testOAuth2RejectsUserWithPendingResetRequestInDb() {
        String resetEmail = "pending_reset_test@example.com";
        User resetUser = userRepo.findByEmail(resetEmail);
        if (resetUser == null) {
            resetUser = new User();
            resetUser.setEmail(resetEmail);
        }
        resetUser.setPassword(passwordEncoder.encode("custompassword999"));
        resetUser.setFirstName("Pending");
        resetUser.setLastName("Reset");
        resetUser.setRole("ROLE_USER");
        resetUser.setActive(true);
        resetUser.setLocked(false);
        resetUser.setResetRequested(true);
        userRepo.save(resetUser);

        PasswordResetRequest req = new PasswordResetRequest(resetEmail, "PENDING");
        req.setRequestedAt(LocalDateTime.now());
        resetRepo.save(req);

        Map<String, Object> attributes = new HashMap<>();
        attributes.put("email", resetEmail);
        attributes.put("name", "Pending User");
        OAuth2User mockOAuth2User = new DefaultOAuth2User(
                Collections.emptyList(),
                attributes,
                "email"
        );

        OAuth2AuthenticationException exception = assertThrows(OAuth2AuthenticationException.class, () -> {
            customOAuth2UserService.processOAuth2User(mockOAuth2User);
        });

        assertEquals("reset_in_progress", exception.getError().getErrorCode());
    }

    @Test
    public void testOAuth2RejectsUserWithDefault0000Password() {
        String tempPassEmail = "temp_pass_test@example.com";
        User tempUser = userRepo.findByEmail(tempPassEmail);
        if (tempUser == null) {
            tempUser = new User();
            tempUser.setEmail(tempPassEmail);
        }
        tempUser.setPassword(passwordEncoder.encode("0000")); // BCrypt hash of "0000"
        tempUser.setVaultPassword("0000");
        tempUser.setFirstName("Temp");
        tempUser.setLastName("Password");
        tempUser.setRole("ROLE_USER");
        tempUser.setActive(true);
        tempUser.setLocked(false);
        tempUser.setResetRequested(false);
        userRepo.save(tempUser);

        Map<String, Object> attributes = new HashMap<>();
        attributes.put("email", tempPassEmail);
        attributes.put("name", "Temp User");
        OAuth2User mockOAuth2User = new DefaultOAuth2User(
                Collections.emptyList(),
                attributes,
                "email"
        );

        OAuth2AuthenticationException exception = assertThrows(OAuth2AuthenticationException.class, () -> {
            customOAuth2UserService.processOAuth2User(mockOAuth2User);
        });

        assertEquals("reset_in_progress", exception.getError().getErrorCode());
    }

    @Test
    public void testInstantSessionInvalidationWhenUserFrozen() {
        User sessionUser = userRepo.findByEmail("session_freeze_test@example.com");
        if (sessionUser == null) {
            sessionUser = new User();
            sessionUser.setEmail("session_freeze_test@example.com");
        }
        sessionUser.setPassword(passwordEncoder.encode("secret123"));
        sessionUser.setFirstName("Session");
        sessionUser.setLastName("Test");
        sessionUser.setRole("ROLE_USER");
        sessionUser.setActive(true);
        sessionUser.setLocked(false);
        sessionUser = userRepo.save(sessionUser);

        // Register an active session for sessionUser
        String sessionId = "test-session-" + System.currentTimeMillis();
        CustomUserDetails principal = new CustomUserDetails(sessionUser);
        sessionRegistry.registerNewSession(sessionId, principal);

        List<SessionInformation> sessionsBefore = sessionRegistry.getAllSessions(principal, false);
        assertEquals(1, sessionsBefore.size());
        assertFalse(sessionsBefore.get(0).isExpired());

        // Admin freezes sessionUser
        adminController.toggleUserFreeze(sessionUser.getId());

        // Target user should now be locked
        User updated = userRepo.findById(sessionUser.getId()).orElseThrow();
        assertTrue(updated.isLocked());
        assertEquals("FROZEN", updated.getStatus());

        // Session must be expired immediately
        List<SessionInformation> sessionsAfter = sessionRegistry.getAllSessions(principal, false);
        assertEquals(0, sessionsAfter.size());

        // Check includeExpiredSessions=true
        List<SessionInformation> allSessions = sessionRegistry.getAllSessions(principal, true);
        assertEquals(1, allSessions.size());
        assertTrue(allSessions.get(0).isExpired());
    }

    private SecurityContext createSecurityContext(User user) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(
            new UsernamePasswordAuthenticationToken(user.getEmail(), "password",
                Collections.singletonList(new SimpleGrantedAuthority(user.getRole() != null ? user.getRole() : "ROLE_USER")))
        );
        return context;
    }

    @Test
    public void testUpdateProfileWithWeakPasswordRejected() throws Exception {
        String email = "update_weak_test@example.com";
        User user = userRepo.findByEmail(email);
        if (user == null) {
            user = new User();
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode("originalValid1#"));
            user.setVaultPassword("originalValid1#");
            user.setFirstName("OldFirst");
            user.setLastName("OldLast");
            user.setRole("ROLE_USER");
            user.setActive(true);
            user = userRepo.save(user);
        }

        mockMvc.perform(post("/updateProfile")
                .sessionAttr("SPRING_SECURITY_CONTEXT", createSecurityContext(user))
                .sessionAttr("loggedInUser", user)
                .param("firstName", "NewFirst")
                .param("lastName", "NewLast")
                .param("jobTitle", "Engineer")
                .param("newPassword", "12345"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard?error=weak_password"));

        User refreshed = userRepo.findByEmail(email);
        assertTrue(passwordEncoder.matches("originalValid1#", refreshed.getPassword()),
                "Password must not be changed when weak password is provided");
        assertEquals("originalValid1#", refreshed.getVaultPassword());
    }

    @Test
    public void testUpdateProfileWithBlankPasswordLeavesExistingPasswordIntact() throws Exception {
        String email = "update_blank_test@example.com";
        User user = userRepo.findByEmail(email);
        if (user == null) {
            user = new User();
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode("originalValid1#"));
            user.setVaultPassword("originalValid1#");
            user.setFirstName("InitialFirst");
            user.setLastName("InitialLast");
            user.setRole("ROLE_USER");
            user.setActive(true);
            user = userRepo.save(user);
        }

        mockMvc.perform(post("/updateProfile")
                .sessionAttr("SPRING_SECURITY_CONTEXT", createSecurityContext(user))
                .sessionAttr("loggedInUser", user)
                .param("firstName", "UpdatedFirst")
                .param("lastName", "UpdatedLast")
                .param("jobTitle", "Architect")
                .param("newPassword", ""))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        User refreshed = userRepo.findByEmail(email);
        assertEquals("UpdatedFirst", refreshed.getFirstName());
        assertTrue(passwordEncoder.matches("originalValid1#", refreshed.getPassword()));
        assertEquals("originalValid1#", refreshed.getVaultPassword());
    }

    @Test
    public void testUpdateProfileWithStrongPasswordAccepted() throws Exception {
        String email = "update_strong_test@example.com";
        User user = userRepo.findByEmail(email);
        if (user == null) {
            user = new User();
            user.setEmail(email);
            user.setPassword(passwordEncoder.encode("originalValid1#"));
            user.setVaultPassword("originalValid1#");
            user.setFirstName("InitialFirst");
            user.setLastName("InitialLast");
            user.setRole("ROLE_USER");
            user.setActive(true);
            user = userRepo.save(user);
        }

        mockMvc.perform(post("/updateProfile")
                .sessionAttr("SPRING_SECURITY_CONTEXT", createSecurityContext(user))
                .sessionAttr("loggedInUser", user)
                .param("firstName", "UpdatedFirst")
                .param("lastName", "UpdatedLast")
                .param("jobTitle", "Architect")
                .param("newPassword", "newValid1#Strong"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/dashboard"));

        User refreshed = userRepo.findByEmail(email);
        assertEquals("UpdatedFirst", refreshed.getFirstName());
        assertTrue(passwordEncoder.matches("newValid1#Strong", refreshed.getPassword()),
                "BCrypt password must be updated to new strong password");
        assertEquals("newValid1#Strong", refreshed.getVaultPassword());
    }
}
