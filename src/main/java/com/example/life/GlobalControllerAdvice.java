package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import jakarta.servlet.http.HttpSession;

@ControllerAdvice
public class GlobalControllerAdvice {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetRequestRepository resetRepo;

    @ModelAttribute("currentUser")
    public User getCurrentUser(HttpSession session) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return null;
        }

        String email = null;
        Object principal = auth.getPrincipal();
        if (principal instanceof UserDetails) {
            email = ((UserDetails) principal).getUsername();
        } else if (principal instanceof OAuth2User) {
            email = ((OAuth2User) principal).getAttribute("email");
        } else {
            email = auth.getName();
        }

        if (email != null) {
            User user = userRepository.findByEmail(email);
            if (user != null) {
                if (session != null) {
                    session.setAttribute("loggedInUser", user);
                }
                if (resetRepo != null) {
                    var reqs = resetRepo.findByEmailOrderByRequestedAtDesc(email.toLowerCase());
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
                return user;
            }
        }

        if (session != null && session.getAttribute("loggedInUser") != null) {
            return (User) session.getAttribute("loggedInUser");
        }

        return null;
    }

    @ModelAttribute("isTrialActive")
    public boolean isTrialActive(HttpSession session) {
        User user = getCurrentUser(session);
        return user != null && user.isTrialActive();
    }

    @ModelAttribute("trialDaysRemaining")
    public long getTrialDaysRemaining(HttpSession session) {
        User user = getCurrentUser(session);
        return user != null ? user.getTrialDaysRemaining() : 0L;
    }

    @ModelAttribute("hasCommanderAccess")
    public boolean hasCommanderAccess(HttpSession session) {
        User user = getCurrentUser(session);
        return user != null && user.hasPremiumAccess(SubscriptionTier.COMMANDER);
    }

    @ModelAttribute("hasProAccess")
    public boolean hasProAccess(HttpSession session) {
        User user = getCurrentUser(session);
        return user != null && user.hasPremiumAccess(SubscriptionTier.PRO_COMMANDER);
    }

    @ModelAttribute("hasEnterpriseAccess")
    public boolean hasEnterpriseAccess(HttpSession session) {
        User user = getCurrentUser(session);
        return user != null && user.hasPremiumAccess(SubscriptionTier.ENTERPRISE_NEXUS);
    }
}
