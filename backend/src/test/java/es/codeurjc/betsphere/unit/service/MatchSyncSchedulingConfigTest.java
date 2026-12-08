package es.codeurjc.betsphere.unit.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import es.codeurjc.betsphere.config.MatchSyncSchedulingConfig;
import es.codeurjc.betsphere.config.MatchSyncProperties;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.service.MatchSyncScheduler;
import es.codeurjc.betsphere.service.MatchSyncService;

class MatchSyncSchedulingConfigTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(MatchSyncSchedulingConfig.class, MatchSyncScheduler.class)
            .withBean(Clock.class, Clock::systemUTC)
            .withBean(ExternalMatchReferenceRepository.class, () -> mock(ExternalMatchReferenceRepository.class))
            .withBean(MatchSyncService.class, () -> mock(MatchSyncService.class))
            .withPropertyValues("betsphere.sync.interval=PT1M", "betsphere.sync.look-ahead=PT2H", "betsphere.sync.look-back=PT24H",
                    "betsphere.sync.retry-backoff=PT5M", "betsphere.sync.batch-size=20", "betsphere.sync.max-requests-per-cycle=2",
                    "betsphere.sync.match-zone=Europe/Madrid");

    @Test
    void backgroundCallsAreDisabledUnlessExplicitlyEnabled() {
        context.run(application -> assertThat(application).doesNotHaveBean(MatchSyncScheduler.class));
    }

    @Test
    void enablingTheFeatureBindsSettingsAndRegistersTheScheduledTask() {
        context.withPropertyValues("betsphere.sync.enabled=true").run(application -> {
            assertThat(application).hasNotFailed().hasSingleBean(MatchSyncScheduler.class);
            assertThat(application.getBean(MatchSyncProperties.class).batchSize()).isEqualTo(20);
            assertThat(application).hasSingleBean(org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor.class);
        });
    }
}
