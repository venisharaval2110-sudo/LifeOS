package com.example.life;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class LegacyProtocolService {

    @Autowired
    private UserRepository userRepo;

    @Autowired
    private JavaMailSender mailSender;

    @org.springframework.beans.factory.annotation.Value("${spring.mail.username:noreply@lifeos.local}")
    private String senderEmail;

    @org.springframework.beans.factory.annotation.Value("${app.base-url:http://localhost:8080}")
    private String appBaseUrl;

    // This runs automatically every night at Midnight
    @Scheduled(cron = "0 0 0 * * ?")
    public void runDailyFailsafeCheck() {
        System.out.println("[SYSTEM] Running Daily Dead Man's Switch Protocol...");
        executeFailsafeLogic();
    }

    // The core logic separated so we can manually trigger it for testing
    public void executeFailsafeLogic() {
        List<User> allUsers = userRepo.findAll();

        for (User user : allUsers) {
            // Only check users who have the switch turned ON and possess active subscription access
            if (user.isFailsafeEnabled() && user.hasPremiumAccess(SubscriptionTier.COMMANDER) && user.getLastActiveDate() != null && user.getHeirEmail() != null) {
                
                long daysOffline = ChronoUnit.DAYS.between(user.getLastActiveDate(), LocalDateTime.now());
                
                if (daysOffline >= user.getTriggerDays()) {
                    System.out.println("[ALERT] User " + user.getEmail() + " has been offline for " + daysOffline + " days. TRIGGERING PROTOCOL.");
                    
                    sendLegacyEmail(user);
                    
                    // Turn off the switch so we don't spam the heir every single day after it triggers
                    user.setFailsafeEnabled(false);
                    userRepo.save(user);
                }
            }
        }
    }

    private void sendLegacyEmail(User deceasedUser) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(deceasedUser.getHeirEmail());
        
        // REQUIRED: Verifies the sender identity
        message.setFrom(senderEmail != null ? senderEmail : "venisharaval2110@gmail.com"); 
        
        message.setSubject("URGENT: LifeOS Digital Vault Access Granted");
        
        // Grab the user's actual vault password from the database
        String vaultPassword = deceasedUser.getVaultPassword();
        if (vaultPassword == null || vaultPassword.trim().isEmpty()) {
            vaultPassword = deceasedUser.getPassword();
        }
        
        // Inject the password and login instructions into the email text
        message.setText(
            "Hello,\n\n" +
            "You have been designated as the Trusted Heir for " + deceasedUser.getFullName() + " (" + deceasedUser.getEmail() + ").\n\n" +
            "Because this user has been inactive on the LifeOS system for their designated timeframe, their Dead Man's Switch has automatically triggered.\n\n" +
            "As per their instructions, their encrypted digital vault and physical asset register are now prepared for legacy transfer.\n\n" +
            "=== SECURE ACCESS CREDENTIALS ===\n" +
            "Account Holder: " + deceasedUser.getFullName() + "\n" +
            "Login Email: " + deceasedUser.getEmail() + "\n" +
            "Digital Vault Password: " + vaultPassword + "\n" +
            "System Login URL: " + appBaseUrl + "/ \n\n" +
            "Please log in immediately to secure the inherited assets."
        );
        
        try {
            mailSender.send(message);
            System.out.println("[SUCCESS] Legacy Protocol email sent to " + deceasedUser.getHeirEmail());
        } catch (Exception e) {
            System.out.println("[ERROR] Failed to send Legacy email: " + e.getMessage());
        }
    }

    public void sendTestLegacyEmail(User user, String heirEmail) {
        if (user != null && !user.hasPremiumAccess(SubscriptionTier.COMMANDER)) {
            throw new IllegalStateException("તમે સબસ્ક્રિપ્શન નથી લીધું એટલે તમે આ વાળી ફંક્શનાલિટી યુઝ નહીં કરી શકો. આને યુઝ કરવા માટે તમારે સબસ્ક્રિપ્શન લેવું પડશે.");
        }

        String targetEmail = (heirEmail != null && !heirEmail.trim().isEmpty()) 
                ? heirEmail.trim() 
                : (user != null ? user.getHeirEmail() : null);
        
        if (targetEmail == null || targetEmail.trim().isEmpty()) {
            throw new IllegalArgumentException("No heir email address specified.");
        }

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(targetEmail);
        message.setFrom(senderEmail != null ? senderEmail : "noreply@lifeos.local"); 
        message.setSubject("[SIMULATION TEST] URGENT: LifeOS Digital Vault Access Granted");
        
        String testVaultPassword = user.getVaultPassword();
        if (testVaultPassword == null || testVaultPassword.trim().isEmpty()) {
            testVaultPassword = user.getPassword();
        }
        
        message.setText(
            "*** THIS IS A SIMULATION TEST OF THE LIFEOS DEAD MAN'S SWITCH PROTOCOL ***\n\n" +
            "Hello,\n\n" +
            "You have been designated as the Trusted Heir for " + user.getFullName() + " (" + user.getEmail() + ").\n\n" +
            "This transmission confirms that your Dead Man's Switch protocol is functional.\n" +
            "If the account holder remains inactive for their designated timeframe (" + (user.getTriggerDays() != null ? user.getTriggerDays() : 90) + " days), this automated alert will transfer vault access to you.\n\n" +
            "=== SIMULATED SECURE ACCESS CREDENTIALS ===\n" +
            "Account Holder: " + user.getFullName() + "\n" +
            "Login Email: " + user.getEmail() + "\n" +
            "Digital Vault Password: " + testVaultPassword + "\n" +
            "System Login URL: " + appBaseUrl + "/ \n\n" +
            "Verification Status: SIMULATION COMPLETED SUCCESSFULLY."
        );
        
        mailSender.send(message);
        System.out.println("[SUCCESS] Manual Dead Man's Switch test email sent to " + targetEmail);
    }
}