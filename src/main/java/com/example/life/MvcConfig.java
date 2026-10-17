package com.example.life;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class MvcConfig implements WebMvcConfigurer {
    // Resource handlers for /uploads/** and /downloads/** are centrally managed in WebConfig.java
}