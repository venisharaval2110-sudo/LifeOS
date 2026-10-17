package com.example.life;

import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import java.time.Duration;

@Configuration
public class NetworkConfig {

    @Bean
    public RestClientCustomizer aiTimeoutCustomizer() {
        return builder -> {
            // This replaces the default 60-second timer with a modern Java HTTP client
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory();
            
            // Give the AI 10 full minutes to write long schedules or essays
            factory.setReadTimeout(Duration.ofMinutes(10)); 
            
            builder.requestFactory(factory);
        };
    }
}