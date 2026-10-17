package com.example.life;

import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Controller for the Admin Trial & Subscription Testing Lab.
 * Exclusively restricted to authenticated administrators in authorized dev/staging environments.
 */
@Controller
public class AdminTrialLabController {

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private TrialOverrideService trialOverrideService;

    @Autowired
    private SecurityLogRepository securityLogRepo;

    private boolean checkAdminUnlocked(HttpSession session) {
        if (session == null) return false;
        User admin = (User) session.getAttribute("loggedInUser");
        if (admin == null || !"ROLE_ADMIN".equals(admin.getRole())) {
            return false;
        }
        return session.getAttribute("adminUnlocked") != null;
    }

    /**
     * Dedicated Admin Trial Testing Lab view.
     */
    @GetMapping("/admin/trial-lab")
    public String showTrialLab(
            @RequestParam(value = "userId", required = false) Long userId,
            @RequestParam(value = "query", required = false) String query,
            @RequestParam(value = "simulated", required = false) Boolean simulated,
            @RequestParam(value = "reset", required = false) Boolean reset,
            HttpSession session,
            Model model) {

        User admin = (User) session.getAttribute("loggedInUser");
        if (admin == null || !"ROLE_ADMIN".equals(admin.getRole())) {
            return "redirect:/access-denied";
        }

        if (session.getAttribute("adminUnlocked") == null) {
            return "redirect:/admin/lock";
        }

        boolean labEnabled = trialOverrideService.isLabEnabled();
        model.addAttribute("labEnabled", labEnabled);
        model.addAttribute("currentUser", admin);
        model.addAttribute("activeNav", "trial-lab");

        if (!labEnabled) {
            model.addAttribute("error", "Admin Trial Testing Lab is safely disabled in this environment (lifeos.admin.trial-lab.enabled=false).");
            return "admin_trial_lab";
        }

        List<User> allUsers = userRepo.findAll();
        model.addAttribute("allUsers", allUsers);
        model.addAttribute("totalUsersCount", allUsers.size());

        List<TrialSimulationOverride> activeOverrides = trialOverrideService.getAllActiveOverrides();
        model.addAttribute("activeSimulationsCount", activeOverrides.size());
        model.addAttribute("activeSimulations", activeOverrides);

        List<SecurityLog> labLogs = securityLogRepo.findAllByOrderByTimestampDesc().stream()
                .filter(l -> l.getEvent() != null && (l.getEvent().contains("trial simulation") || l.getEvent().contains("TRIAL_EXPIRED") || l.getEvent().contains("Testing Lab")))
                .limit(10)
                .collect(Collectors.toList());
        model.addAttribute("labLogs", labLogs);

        // Target user selection logic
        User targetUser = null;
        if (userId != null) {
            targetUser = userRepo.findById(userId).orElse(null);
        } else if (query != null && !query.trim().isEmpty()) {
            String q = query.trim().toLowerCase();
            targetUser = allUsers.stream()
                    .filter(u -> (u.getEmail() != null && u.getEmail().toLowerCase().contains(q)) ||
                                 (u.getFullName() != null && u.getFullName().toLowerCase().contains(q)))
                    .findFirst()
                    .orElse(null);
        }

        if (targetUser != null) {
            model.addAttribute("selectedUser", targetUser);
            Optional<TrialSimulationOverride> activeOverride = trialOverrideService.getActiveOverride(targetUser.getId());
            model.addAttribute("activeOverride", activeOverride.orElse(null));
            model.addAttribute("isOverrideActive", activeOverride.isPresent());

            EffectiveEntitlementDto entitlements = trialOverrideService.calculateEffectiveEntitlements(targetUser);
            model.addAttribute("entitlements", entitlements);
        }

        if (Boolean.TRUE.equals(simulated)) {
            model.addAttribute("successMsg", "7-Day Free Trial expiration simulation activated successfully! You can now log in as this user in another session to verify restrictions.");
        } else if (Boolean.TRUE.equals(reset)) {
            model.addAttribute("infoMsg", "Simulation reset successfully. Real database subscription state has been restored.");
        }

        return "admin_trial_lab";
    }

    /**
     * Activate 7-Day Free Trial expiration simulation for target user.
     */
    @PostMapping("/admin/trial-lab/simulate")
    public String activateSimulation(
            @RequestParam("userId") Long userId,
            @RequestParam(value = "reason", required = false) String reason,
            HttpSession session) {

        if (!checkAdminUnlocked(session)) {
            return "redirect:/admin/lock";
        }

        if (!trialOverrideService.isLabEnabled()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin Trial Testing Lab is disabled.");
        }

        User admin = (User) session.getAttribute("loggedInUser");
        String adminEmail = admin != null ? admin.getEmail() : "ADMIN";

        trialOverrideService.activateTrialExpiredSimulation(userId, adminEmail, reason);
        return "redirect:/admin/trial-lab?userId=" + userId + "&simulated=true";
    }

    /**
     * Reset simulation and restore real database state for target user.
     */
    @PostMapping("/admin/trial-lab/reset")
    public String resetSimulation(
            @RequestParam("userId") Long userId,
            HttpSession session) {

        if (!checkAdminUnlocked(session)) {
            return "redirect:/admin/lock";
        }

        if (!trialOverrideService.isLabEnabled()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin Trial Testing Lab is disabled.");
        }

        User admin = (User) session.getAttribute("loggedInUser");
        String adminEmail = admin != null ? admin.getEmail() : "ADMIN";

        trialOverrideService.resetSimulation(userId, adminEmail);
        return "redirect:/admin/trial-lab?userId=" + userId + "&reset=true";
    }

    /**
     * REST API for live effective entitlements & simulation status.
     */
    @GetMapping("/api/admin/trial-lab/status/{userId}")
    @ResponseBody
    public ResponseEntity<?> getEffectiveStatus(
            @PathVariable Long userId,
            HttpSession session) {

        User admin = (User) session.getAttribute("loggedInUser");
        if (admin == null || !"ROLE_ADMIN".equals(admin.getRole())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Admin role required"));
        }

        if (!trialOverrideService.isLabEnabled()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Trial testing lab disabled"));
        }

        User user = userRepo.findById(userId).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "User not found"));
        }

        EffectiveEntitlementDto dto = trialOverrideService.calculateEffectiveEntitlements(user);
        return ResponseEntity.ok(dto);
    }
}
