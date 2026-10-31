package com.example.life;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.HandlerInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    // ========================================================
    // 1. EXISTING RULE: File Uploads & Digital Vault
    // ========================================================
    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path rootProfilesDir = Paths.get("uploads/profiles").toAbsolutePath().normalize();
        String rootProfilesUri = rootProfilesDir.toUri().toString();
        if (!rootProfilesUri.endsWith("/")) rootProfilesUri += "/";

        // Security Hardening: Only allow access to user profile images.
        // Private vault documents and downloads are strictly served via authenticated controller endpoints.
        registry.addResourceHandler("/uploads/profiles/**")
                .addResourceLocations(rootProfilesUri, "file:./uploads/profiles/");
    }

    // ========================================================
    // 2. THE FIX: Spring Security Lockdown Interceptor
    // ========================================================
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
                
                // If the Lockdown is active, intercept every click
                if (AdminController.isSystemLockdownActive) {
                    String path = request.getRequestURI();
                    
                    // Allow CSS, JS, Images, Login, and Admin routes to still function
                    if (!path.startsWith("/admin") && !path.equals("/lockdown") && !path.equals("/logout") && !path.equals("/") && !path.equals("/register") && !path.equals("/request-password-reset") && !path.contains(".")) {
                        
                        // THE FIX: Ask Spring Security directly who is logged in, bypassing the session delay!
                        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
                        
                        if (auth != null && auth.isAuthenticated() && !auth.getPrincipal().equals("anonymousUser")) {
                            
                            // Check if they have the ADMIN role
                            boolean isAdmin = auth.getAuthorities().stream()
                                    .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
                            
                            // If they are a normal user, drop the hammer!
                            if (!isAdmin) {
                                response.sendRedirect("/lockdown");
                                return false; // Hard stop the request
                            }
                        }
                    }
                }
                return true;
            }
        });

        // ========================================================
        // 3. SECURE VAULT AUTO-LOCK INTERCEPTOR
        // Automatically locks the Digital Vault server-side whenever
        // the user navigates outside the protected vault perimeter.
        // ========================================================
        registry.addInterceptor(new HandlerInterceptor() {
            @Override
            public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
                String path = request.getRequestURI();
                if (path == null) return true;

                // Strip context path if present
                String contextPath = request.getContextPath();
                if (contextPath != null && !contextPath.isEmpty() && path.startsWith(contextPath)) {
                    path = path.substring(contextPath.length());
                }

                // Skip static assets, bundles, scripts, styles, media, and error dispatchers
                if (path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/images/")
                        || path.startsWith("/assets/") || path.startsWith("/uploads/") || path.startsWith("/downloads/")
                        || path.startsWith("/favicon") || path.startsWith("/apple-touch-icon") || path.equals("/error")
                        || path.contains(".") || path.startsWith("/api/") || path.equals("/")) {
                    return true;
                }

                // If path is inside the Digital Vault area or its actions/sub-routes, keep unlocked
                if (isVaultPerimeterPath(path)) {
                    return true;
                }

                // Only invalidate vault unlock state when explicitly navigating to an external page route
                if (isExplicitNonVaultPageRoute(path)) {
                    HttpSession session = request.getSession(false);
                    if (session != null && (Boolean.TRUE.equals(session.getAttribute("vault_unlocked")) || Boolean.TRUE.equals(session.getAttribute("vaultUnlocked")))) {
                        session.removeAttribute("vaultUnlocked");
                        session.removeAttribute("vault_unlocked");
                        session.removeAttribute("active_vault_module");
                        session.removeAttribute("isFakeVault");
                    }
                }
                return true;
            }

            private boolean isExplicitNonVaultPageRoute(String path) {
                return path.equals("/dashboard") || path.startsWith("/dashboard/")
                        || path.equals("/career") || path.startsWith("/career/")
                        || path.equals("/wellness") || path.startsWith("/wellness/")
                        || path.equals("/sanctuary") || path.equals("/forge") || path.equals("/vision") || path.equals("/physical")
                        || path.equals("/logout");
            }

            private boolean isVaultPerimeterPath(String path) {
                // 1. Digital vault main views, folder queries, category tabs, and sub-module pages
                if (path.startsWith("/digital")) return true;
                if (path.equals("/identity") || path.equals("/secrets") || path.equals("/subs") || path.equals("/assets")) return true;
                if (path.equals("/pocket-lawyer") || path.equals("/vault-lock") || path.equals("/lockVault") || path.equals("/unlockVault")) return true;

                // 2. Vault action endpoints (documents, cards, secrets, subscriptions, assets)
                if (path.startsWith("/deleteDoc/") || path.equals("/renameDoc") || path.startsWith("/exportBills")
                        || path.equals("/uploadDocument") || path.startsWith("/api/files/") || path.equals("/file-logs")
                        || path.startsWith("/api/audit/")) {
                    return true;
                }
                if (path.startsWith("/deleteCard/") || path.equals("/addCard")) return true;
                if (path.startsWith("/deleteSecret/") || path.equals("/addSecret")) return true;
                if (path.startsWith("/deleteSub/") || path.equals("/addSub")) return true;
                if (path.startsWith("/deleteAsset/") || path.equals("/addAsset")) return true;

                // 3. Background API and AJAX endpoints (must never trigger auto-lock)
                if (path.startsWith("/api/")) return true;

                // 4. User profile update from modal (stays on current page)
                if (path.equals("/updateProfile")) return true;

                return false;
            }
        });
    }
}
