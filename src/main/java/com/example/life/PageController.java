package com.example.life;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    // Safely handles the /landing route
    @GetMapping("/landing")
    public String showLandingPage() {
        return "index";
    }

    // Handles the Spring Security 404 error WITHOUT crashing the MainController
    @GetMapping("/login")
    public String showLoginPage() {
        return "login"; 
    }
}