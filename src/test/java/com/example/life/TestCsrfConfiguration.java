package com.example.life;

import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

@Configuration
public class TestCsrfConfiguration {

    @Bean
    public MockMvcBuilderCustomizer csrfMockMvcBuilderCustomizer() {
        return builder -> builder.defaultRequest(get("/").with(csrf()));
    }
}
