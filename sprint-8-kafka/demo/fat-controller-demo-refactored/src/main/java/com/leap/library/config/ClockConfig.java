package com.leap.library.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * "Today" comes from this bean instead of LocalDate.now(), so a test can
 * replace it with Clock.fixed(...) and pin the date.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
