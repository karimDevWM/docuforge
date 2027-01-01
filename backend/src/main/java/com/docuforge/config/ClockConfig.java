package com.docuforge.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Time as a dependency.
 *
 * <p>Retention is a promise with a deadline, and a test that proves a job expires must be able to
 * move the clock rather than sleep for an hour. Injecting {@link Clock} is what makes
 * {@code #33}'s purge testable at all.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }
}
