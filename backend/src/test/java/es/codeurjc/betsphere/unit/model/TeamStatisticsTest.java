package es.codeurjc.betsphere.unit.model;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;
import es.codeurjc.betsphere.model.*;
import es.codeurjc.betsphere.dto.TeamStatisticsDTO;

class TeamStatisticsTest {
    @Test
    void emptySamplesHaveNoAverageAndResultChangesAreReversible() {
        Sport sport = new Sport("Football", null); sport.setScoreRule(ScoreRule.FOOTBALL);
        TeamStatistics stats = new TeamStatistics(new Team(), new Competition("League", "Spain", sport, null), 2026);
        assertThat(org.mapstruct.factory.Mappers.getMapper(es.codeurjc.betsphere.dto.TeamStatisticsMapper.class).toDTO(stats).hasResults()).isFalse();
        assertThat(org.mapstruct.factory.Mappers.getMapper(es.codeurjc.betsphere.dto.TeamStatisticsMapper.class).toDTO(stats).goalsForPerMatch()).isNull();
        TeamStatisticsChange draw = TeamStatisticsChange.result(0, 0, 1);
        assertThat(draw.totalMatches()).isEqualTo(1);
        assertThat(draw.draws()).isEqualTo(1);
        assertThat(draw.goalsFor()).isZero();
        assertThat(draw.plus(TeamStatisticsChange.result(0, 0, -1))).isEqualTo(TeamStatisticsChange.ZERO);
        assertThat(TeamStatisticsChange.result(3, 1, -1).plus(draw))
                .isEqualTo(new TeamStatisticsChange(0, -1, 1, 0, -3, -1));
        assertThatThrownBy(() -> TeamStatisticsChange.result(-1, 0, 1)).isInstanceOf(IllegalArgumentException.class);
    }
}
