package es.codeurjc.betsphere.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@ConditionalOnProperty(name = "betsphere.sync.enabled", havingValue = "true")
@EnableConfigurationProperties(MatchSyncProperties.class)
@EnableScheduling
public class MatchSyncSchedulingConfig {
}
