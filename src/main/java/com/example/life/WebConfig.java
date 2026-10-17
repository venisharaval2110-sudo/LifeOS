package com.example.life;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.HandlerInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
        Path rootUploadDir = Paths.get("uploads").toAbsolutePath().normalize();
        Path rootProfilesDir = Paths.get("uploads/profiles").toAbsolutePath().normalize();
        Path staticUploadDir = Paths.get("src/main/resources/static/uploads").toAbsolutePath().normalize();
        Path downloadDir = Paths.get("src/main/resources/static/downloads").toAbsolutePath().normalize();

        String rootUri = rootUploadDir.toUri().toString();
        if (!rootUri.endsWith("/")) rootUri += "/";
        String rootProfilesUri = rootProfilesDir.toUri().toString();
        if (!rootProfilesUri.endsWith("/")) rootProfilesUri += "/";
        String staticUri = staticUploadDir.toUri().toString();
        if (!staticUri.endsWith("/")) staticUri += "/";
        String downloadUri = downloadDir.toUri().toString();
        if (!downloadUri.endsWith("/")) downloadUri += "/";

        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(rootUri, rootProfilesUri, staticUri, "file:./uploads/", "file:./uploads/profiles/");

        registry.addResourceHandler("/downloads/**")
                .addResourceLocations(downloadUri, "file:./src/main/resources/static/downloads/");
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
    }
}