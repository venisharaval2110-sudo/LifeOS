package com.example.life;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import jakarta.servlet.http.HttpSession;

@Controller
public class SubscriptionController {

    @GetMapping({"/subscription", "/pricing"})
    public String showSubscriptionPage(HttpSession session, Model model) {
        // Security check: If the user is not logged in, kick them back to the login terminal
        if (session.getAttribute("loggedInUser") == null) {
            return "redirect:/login";
        }
        
        // This tells Spring Boot to render the subscription.html file we just built
        return "subscription"; 
    }
}