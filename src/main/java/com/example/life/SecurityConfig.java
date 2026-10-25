package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.security.core.session.SessionRegistryImpl;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.session.HttpSessionEventPublisher;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;

import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Autowired
    private CustomOAuth2UserService customOAuth2UserService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetRequestRepository resetRepo;

    @Bean
    public SessionRegistry sessionRegistry() {
        return new SessionRegistryImpl();
    }

    @Bean
    public HttpSessionEventPublisher httpSessionEventPublisher() {
        return new HttpSessionEventPublisher();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable()) // Prevents POST requests from being blocked
            
            // === SECURITY HEADERS: Frame Options (PDF Viewer) + Content Type Sniffing Defense + Referrer Policy ===
            .headers(headers -> headers
                .frameOptions(frame -> frame.sameOrigin())
                .contentTypeOptions(contentType -> {})
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
            )
            
            .authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/admin/broadcast/current").permitAll()
                .requestMatchers("/admin/**", "/api/admin/**").hasRole("ADMIN") 
                .requestMatchers("/", "/landing", "/login", "/register", "/api/auth/**", "/css/**", "/js/**", "/images/**", "/assets/**", "/uploads/profiles/**", "/api/vault/lock", "/error").permitAll()
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/") // Login page template is bound to your root URL route
                .loginProcessingUrl("/login") // Automatically processes standard form POSTs
                .usernameParameter("username") 
                .passwordParameter("password")
                .defaultSuccessUrl("/dashboard", true)
                .failureHandler(authenticationFailureHandler())
                .permitAll()
            )
            // === NEW SECTION: INTERCEPTS & HANDLES GOOGLE OAUTH FLOW ===
            .oauth2Login(oauth2 -> oauth2
                .loginPage("/") // Fallback routing if OAuth errors happen
                .defaultSuccessUrl("/dashboard", true) // Send them directly into the Digi-Locker system
                .userInfoEndpoint(userInfo -> userInfo
                    .userService(customOAuth2UserService) // Connects the bridge!
                )
                .successHandler(oauth2AuthenticationSuccessHandler())
                .failureHandler(authenticationFailureHandler())
            )
            .sessionManagement(session -> session
                .sessionFixation(sessionFixation -> sessionFixation.migrateSession())
                .maximumSessions(-1)
                .sessionRegistry(sessionRegistry())
                .expiredUrl("/?error=frozen")
            )
            .logout(logout -> logout
                .logoutUrl("/logout")
                .logoutSuccessUrl("/?logout=true")
                .invalidateHttpSession(true)
                .addLogoutHandler((request, response, authentication) -> {
                    jakarta.servlet.http.HttpSession session = request.getSession(false);
                    if (session != null) {
                        session.removeAttribute("vaultUnlocked");
                        session.removeAttribute("vault_unlocked");
                        session.removeAttribute("active_vault_module");
                        session.removeAttribute("isFakeVault");
                    }
                })
                .permitAll()
            )
            .exceptionHandling(exception -> exception
                .accessDeniedPage("/access-denied") 
            );

        return http.build();
    }

    @Bean
    public AuthenticationFailureHandler authenticationFailureHandler() {
        return (request, response, exception) -> {
            String contextPath = request.getContextPath() != null ? request.getContextPath() : "";
            Throwable root = exception;
            while (root != null && root.getCause() != null && root.getCause() != root) {
                if (root instanceof LockedException) break;
                if (root instanceof OAuth2AuthenticationException) break;
                root = root.getCause();
            }

            boolean isResetInProgress = false;
            boolean isFrozen = (exception instanceof LockedException) || (root instanceof LockedException);

            if (exception instanceof OAuth2AuthenticationException) {
                OAuth2AuthenticationException oauthEx = (OAuth2AuthenticationException) exception;
                if (oauthEx.getError() != null) {
                    if ("reset_in_progress".equalsIgnoreCase(oauthEx.getError().getErrorCode())) {
                        isResetInProgress = true;
                    } else if ("account_frozen".equalsIgnoreCase(oauthEx.getError().getErrorCode())) {
                        isFrozen = true;
                    }
                }
            }
            if (!isResetInProgress && (root instanceof OAuth2AuthenticationException)) {
                OAuth2AuthenticationException oauthEx = (OAuth2AuthenticationException) root;
                if (oauthEx.getError() != null) {
                    if ("reset_in_progress".equalsIgnoreCase(oauthEx.getError().getErrorCode())) {
                        isResetInProgress = true;
                    } else if ("account_frozen".equalsIgnoreCase(oauthEx.getError().getErrorCode())) {
                        isFrozen = true;
                    }
                }
            }
            if (!isResetInProgress && exception.getMessage() != null && exception.getMessage().contains("reset_in_progress")) {
                isResetInProgress = true;
            }
            if (!isFrozen && exception.getMessage() != null && exception.getMessage().toLowerCase().contains("frozen")) {
                isFrozen = true;
            }

            if (isResetInProgress) {
                response.sendRedirect(contextPath + "/?error=reset_in_progress");
            } else if (isFrozen) {
                response.sendRedirect(contextPath + "/?error=frozen");
            } else {
                response.sendRedirect(contextPath + "/?error=invalid");
            }
        };
    }

    @Bean
    public AuthenticationSuccessHandler oauth2AuthenticationSuccessHandler() {
        return (request, response, authentication) -> {
            String contextPath = request.getContextPath() != null ? request.getContextPath() : "";
            String email = null;
            Object principal = authentication.getPrincipal();
            if (principal instanceof OAuth2User) {
                OAuth2User oauthUser = (OAuth2User) principal;
                email = oauthUser.getAttribute("email");
            } else if (principal != null) {
                email = principal.toString();
            }

            if (email != null && userRepository != null) {
                User user = userRepository.findByEmail(email);
                if (user == null) {
                    user = userRepository.findByEmail(email.toLowerCase());
                }

                if (user != null) {
                    boolean hasPendingReset = user.isResetRequested();
                    if (!hasPendingReset && resetRepo != null) {
                        List<PasswordResetRequest> reqs = resetRepo.findByEmailOrderByRequestedAtDesc(email.toLowerCase());
                        if (reqs == null || reqs.isEmpty()) {
                            reqs = resetRepo.findByEmailOrderByRequestedAtDesc(email);
                        }
                        if (reqs != null && reqs.stream().anyMatch(r -> "PENDING".equalsIgnoreCase(r.getStatus()))) {
                            hasPendingReset = true;
                        }
                    }

                    boolean is0000 = false;
                    String pwd = user.getPassword();
                    if (pwd != null) {
                        if ("0000".equals(pwd.trim())) {
                            is0000 = true;
                        } else {
                            try {
                                is0000 = passwordEncoder().matches("0000", pwd.trim());
                            } catch (Exception ignored) {}
                        }
                    }

                    if (hasPendingReset || is0000) {
                        SecurityContextHolder.clearContext();
                        if (request.getSession(false) != null) {
                            request.getSession().invalidate();
                        }
                        response.sendRedirect(contextPath + "/?error=reset_in_progress");
                        return;
                    }

                    if (user.isLocked() || "FROZEN".equalsIgnoreCase(user.getStatus())) {
                        SecurityContextHolder.clearContext();
                        if (request.getSession(false) != null) {
                            request.getSession().invalidate();
                        }
                        response.sendRedirect(contextPath + "/?error=frozen");
                        return;
                    }

                    if (resetRepo != null) {
                        List<PasswordResetRequest> reqs = resetRepo.findByEmailOrderByRequestedAtDesc(email.toLowerCase());
                        if (reqs != null) {
                            for (PasswordResetRequest r : reqs) {
                                if ("APPROVED".equalsIgnoreCase(r.getStatus()) || r.getTemporaryKey() != null) {
                                    r.setStatus("COMPLETED");
                                    r.setTemporaryKey(null);
                                    resetRepo.save(r);
                                }
                            }
                        }
                    }
                }
            }

            response.sendRedirect(contextPath + "/dashboard");
        };
    }

    @Bean
    public org.springframework.security.crypto.password.PasswordEncoder passwordEncoder() {
        return new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder();
    }
}