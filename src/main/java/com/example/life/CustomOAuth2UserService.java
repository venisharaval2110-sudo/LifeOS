package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetRequestRepository passwordResetRequestRepository;

    @Autowired
    @Lazy
    private PasswordEncoder passwordEncoder;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        // Let Spring Boot do the heavy lifting of talking to Google
        OAuth2User oauth2User = super.loadUser(userRequest);
        return processOAuth2User(oauth2User);
    }

    public OAuth2User processOAuth2User(OAuth2User oauth2User) throws OAuth2AuthenticationException {
        if (oauth2User == null) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_user", "OAuth2 user is null", null));
        }

        // Extract the email Google sent back to us
        String email = oauth2User.getAttribute("email");
        
        // Check if this email already exists in our MySQL database
        User existingUser = userRepository.findByEmail(email);
        if (existingUser == null && email != null) {
            existingUser = userRepository.findByEmail(email.toLowerCase());
        }

        if (existingUser != null) {
            // Strict IAM enforcement: deny login if user status is FROZEN
            if (existingUser.isLocked() || "FROZEN".equalsIgnoreCase(existingUser.getStatus())) {
                throw new OAuth2AuthenticationException(
                    new OAuth2Error("account_frozen", "Account is FROZEN by administrator", null)
                );
            }

            // Check reset status during Google Login:
            // 1) Does this user have a 'PENDING' PasswordResetRequest?
            // 2) Is their password currently matching the '0000' BCrypt hash?
            // If EITHER is true, abort the OAuth2 login.
            boolean hasPendingReset = existingUser.isResetRequested();
            if (!hasPendingReset && passwordResetRequestRepository != null && email != null) {
                List<PasswordResetRequest> requests = passwordResetRequestRepository.findByEmailOrderByRequestedAtDesc(email.toLowerCase());
                if (requests == null || requests.isEmpty()) {
                    requests = passwordResetRequestRepository.findByEmailOrderByRequestedAtDesc(email);
                }
                if (requests != null) {
                    for (PasswordResetRequest req : requests) {
                        if ("PENDING".equalsIgnoreCase(req.getStatus())) {
                            hasPendingReset = true;
                            break;
                        }
                    }
                }
            }

            boolean isDefaultTempPassword = false;
            String userPassword = existingUser.getPassword();
            if (userPassword != null && !userPassword.trim().isEmpty()) {
                if ("0000".equals(userPassword.trim())) {
                    isDefaultTempPassword = true;
                } else if (passwordEncoder != null) {
                    try {
                        isDefaultTempPassword = passwordEncoder.matches("0000", userPassword.trim());
                    } catch (Exception ignored) {}
                }
            }

            if (hasPendingReset || isDefaultTempPassword) {
                throw new OAuth2AuthenticationException(
                    new OAuth2Error("reset_in_progress", "Security Protocol: Google Auth is temporarily disabled while a decryption key reset is pending or awaiting manual setup.", null)
                );
            }
        }

        String userRole = "ROLE_USER";
        if (existingUser == null) {
            User newUser = new User();
            newUser.setEmail(email != null ? email.toLowerCase() : "");
            newUser.setPassword("OAUTH2_GOOGLE_USER"); 
            newUser.setRole("ROLE_USER");
            newUser.setSubscriptionTier(SubscriptionTier.FREE);
            newUser.setTrialExpirationDate(java.time.LocalDateTime.now().plusDays(7));
            userRepository.save(newUser);
        } else {
            userRole = existingUser.getRole();
        }

        java.util.List<org.springframework.security.core.GrantedAuthority> authorities = new java.util.ArrayList<>(oauth2User.getAuthorities());
        authorities.add(new org.springframework.security.core.authority.SimpleGrantedAuthority(userRole));
        
        return new org.springframework.security.oauth2.core.user.DefaultOAuth2User(
            authorities, 
            oauth2User.getAttributes(), 
            "email"
        );
    }
}
