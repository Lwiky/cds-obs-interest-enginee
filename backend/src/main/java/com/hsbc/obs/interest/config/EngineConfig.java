package com.hsbc.obs.interest.config;

import com.hsbc.obs.interest.domain.calc.InterestCalculator;
import com.hsbc.obs.interest.domain.tier.SchemeValidator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The domain core is framework-free; it is wired here as a singleton. */
@Configuration
public class EngineConfig {

    @Bean
    public InterestCalculator interestCalculator() {
        return new InterestCalculator();
    }

    @Bean
    public SchemeValidator schemeValidator() {
        return new SchemeValidator();
    }
}
