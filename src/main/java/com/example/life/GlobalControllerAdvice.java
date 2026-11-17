package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

@ControllerAdvice
public class GlobalControllerAdvice {

    private static final String REQUEST_USER_CACHE = "GLOBAL_CONTROLLER_ADVICE_USER";

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordResetRequestRepository resetRepo;

    @ModelAttribute("currentUser")
    public User getCurrentUser(HttpServletRequest request, HttpSession session) {
        if (request != null && request.getAttribute(REQUEST_USER_CACHE) != null) {
            return (User) request.getAttribute(REQUEST_USER_CACHE);
        }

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
            // First check if already cached in session
            if (session != null && session.getAttribute("loggedInUser") != null) {
                User sessionUser = (User) session.getAttribute("loggedInUser");
                if (sessionUser != null && email.equalsIgnoreCase(sessionUser.getEmail())) {
                    if (request != null) {
                        request.setAttribute(REQUEST_USER_CACHE, sessionUser);
                    }
                    return sessionUser;
                }
            }

            User user = userRepository.findByEmail(email);
            if (user != null) {
                if (session != null) {
                    session.setAttribute("loggedInUser", user);
                }
                if (request != null) {
                    request.setAttribute(REQUEST_USER_CACHE, user);
                }
                if (resetRepo != null && user.isResetRequested()) {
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
            User user = (User) session.getAttribute("loggedInUser");
            if (request != null) {
                request.setAttribute(REQUEST_USER_CACHE, user);
            }
            return user;
        }

        return null;
    }

    @ModelAttribute("isTrialActive")
    public boolean isTrialActive(HttpServletRequest request, HttpSession session) {
        User user = getCurrentUser(request, session);
        return user != null && user.isTrialActive();
    }

    @ModelAttribute("trialDaysRemaining")
    public long getTrialDaysRemaining(HttpServletRequest request, HttpSession session) {
        User user = getCurrentUser(request, session);
        return user != null ? user.getTrialDaysRemaining() : 0L;
    }

    @ModelAttribute("hasCommanderAccess")
    public boolean hasCommanderAccess(HttpServletRequest request, HttpSession session) {
        User user = getCurrentUser(request, session);
        return user != null && user.hasPremiumAccess(SubscriptionTier.COMMANDER);
    }

    @ModelAttribute("hasDeadmanAccess")
    public boolean hasDeadmanAccess(HttpServletRequest request, HttpSession session) {
        User user = getCurrentUser(request, session);
        if (user == null) return false;
        User dbUser = userRepository.findById(user.getId()).orElse(user);
        return dbUser.hasDeadmanAccess();
    }

    @ModelAttribute("isPaidCommander")
    public boolean isPaidCommander(HttpServletRequest request, HttpSession session) {
        User user = getCurrentUser(request, session);
        if (user == null) return false;
        User dbUser = userRepository.findById(user.getId()).orElse(user);
        return dbUser.isPaidCommander();
    }

    @ModelAttribute("hasProAccess")
    public boolean hasProAccess(HttpServletRequest request, HttpSession session) {
        User user = getCurrentUser(request, session);
        if (user == null) return false;
        User dbUser = userRepository.findById(user.getId()).orElse(user);
        return dbUser.hasProAccess();
    }

    @ModelAttribute("hasEnterpriseAccess")
    public boolean hasEnterpriseAccess(HttpServletRequest request, HttpSession session) {
        User user = getCurrentUser(request, session);
        if (user == null) return false;
        User dbUser = userRepository.findById(user.getId()).orElse(user);
        return dbUser.getSubscriptionTier() != null && dbUser.getSubscriptionTier().meetsRequirement(SubscriptionTier.ENTERPRISE_NEXUS);
    }
}
