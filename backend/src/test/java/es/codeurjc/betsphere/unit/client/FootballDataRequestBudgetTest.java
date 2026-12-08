package es.codeurjc.betsphere.unit.client;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import es.codeurjc.betsphere.client.footballdata.FootballDataClientException;
import es.codeurjc.betsphere.client.footballdata.FootballDataRequestBudget;

class FootballDataRequestBudgetTest {
    private final Clock clock = mock(Clock.class);
    private final Instant now = Instant.parse("2026-12-08T12:00:00Z");
    private final FootballDataRequestBudget budget = new FootballDataRequestBudget(clock, 2, Duration.ofMinutes(5));

    @BeforeEach
    void setUp() { when(clock.instant()).thenReturn(now); }

    @Test
    void enforcesARollingMinuteAndReleasesCapacityAtTheBoundary() {
        budget.acquire();
        when(clock.instant()).thenReturn(now.plusSeconds(30));
        budget.acquire();
        when(clock.instant()).thenReturn(now.plusSeconds(59));
        assertThatThrownBy(budget::acquire).isInstanceOf(FootballDataClientException.class);
        when(clock.instant()).thenReturn(now.plusSeconds(60));
        budget.acquire();
        assertThatThrownBy(budget::acquire).isInstanceOf(FootballDataClientException.class);
    }

    @Test
    void upstreamQuotaBlocksAllUsesOfTheClientUntilTheCooldownExpires() {
        budget.acquire();
        budget.deferAfterQuotaResponse();
        when(clock.instant()).thenReturn(now.plusSeconds(60));
        assertThatThrownBy(budget::acquire).isInstanceOf(FootballDataClientException.class);
        when(clock.instant()).thenReturn(now.plusSeconds(300));
        budget.acquire();
    }

    @Test
    void cannotConfigureMoreThanTheFreePlanBudget() {
        assertThatThrownBy(() -> new FootballDataRequestBudget(clock, 11, Duration.ofMinutes(5)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
