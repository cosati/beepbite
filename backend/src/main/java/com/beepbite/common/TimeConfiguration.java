package com.beepbite.common;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class TimeConfiguration {
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Zone in which days are counted. Timestamps are stored in UTC. */
    @Bean
    ZoneId userZone(@Value("${beepbite.timezone:Europe/Warsaw}") String timezone) {
        return ZoneId.of(timezone);
    }
}
