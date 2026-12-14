package es.codeurjc.betsphere.unit.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import es.codeurjc.betsphere.model.StatisticsBackfillResult;

import es.codeurjc.betsphere.model.*;
import es.codeurjc.betsphere.repository.*;
import es.codeurjc.betsphere.service.TeamStatisticsService;

class TeamStatisticsServiceTest {
    private final TeamStatisticsRepository summaries = mock(TeamStatisticsRepository.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private final CompetitionRepository competitions = mock(CompetitionRepository.class);
    private final MatchRepository matches = mock(MatchRepository.class);
    private final TeamStatisticsService service = new TeamStatisticsService(summaries, teams, competitions, matches);

    @Test
    void readsTheIndexedSummaryWithoutLoadingMatchHistoryOrTheTeamsStatisticsCollection() {
        Team team = spy(new Team("Club", "Spain", null)); team.setId(7L);
        Sport sport = new Sport("Football", null); sport.setScoreRule(ScoreRule.FOOTBALL);
        Competition competition = new Competition("League", "Spain", sport, null); competition.setId(10L);
        when(teams.findById(7L)).thenReturn(Optional.of(team));
        when(competitions.findById(10L)).thenReturn(Optional.of(competition));
        when(summaries.findByTeamIdAndCompetitionIdAndSeason(7L, 10L, 2026)).thenReturn(Optional.of(new TeamStatistics(team, competition, 2026)));
        assertThat(service.find(7L, 10L, 2026).getTotalMatches()).isZero();
        verify(summaries).findByTeamIdAndCompetitionIdAndSeason(7L, 10L, 2026);
        verify(team, never()).getStatistics(); verifyNoInteractions(matches);
    }

    @Test
    void rejectsInvalidSeasonAndUnboundedBackfillBeforeQuerying() {
        assertThatThrownBy(() -> service.find(7L, 10L, 999)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.backfill(10L, 2026, 0, 101)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.backfill(10L, 2026, -1, 10)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(teams, competitions, matches, summaries);
    }

    @Test
    void backfillRejectsUnsupportedCompetitionsAndMissingCompetitionsBeforeReadingMatches() {
        when(competitions.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.backfill(99L, 2026, 0, 100)).isInstanceOf(java.util.NoSuchElementException.class);
        Sport basketball = new Sport("Basketball", null); basketball.setScoreRule(ScoreRule.BASKETBALL);
        when(competitions.findById(10L)).thenReturn(Optional.of(new Competition("League", "Spain", basketball, null)));
        assertThatThrownBy(() -> service.backfill(10L, 2026, 0, 100)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.seasons(10L)).isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(matches, summaries);
    }

    @Test
    void rechecksScopeAfterAcquiringMatchLockAndStillAdvancesTheCursor() {
        Sport football = new Sport("Football", null); football.setScoreRule(ScoreRule.FOOTBALL);
        Competition competition = new Competition("League", "Spain", football, null); competition.setId(10L);
        when(competitions.findById(10L)).thenReturn(Optional.of(competition));
        when(matches.findStatisticsBackfillIds(eq(10L), eq(2026), eq(0L), any())).thenReturn(java.util.List.of(7L));
        Match changed = new Match(); changed.setCompetition(competition); changed.setSeason(2025);
        when(matches.findByIdForUpdate(7L)).thenReturn(Optional.of(changed));
        StatisticsBackfillResult result = service.backfill(10L, 2026, 0, 1);
        assertThat(result.processed()).isZero(); assertThat(result.nextAfterId()).isEqualTo(7L); assertThat(result.hasMore()).isTrue();
        verifyNoInteractions(summaries);
    }

    @Test
    void otherSportsReturnUnavailableGoalsInsteadOfFootballZeros() {
        Team team = new Team(); team.setId(7L);
        Sport sport = new Sport("Basketball", null); sport.setScoreRule(ScoreRule.BASKETBALL);
        Competition competition = new Competition("League", "Spain", sport, null); competition.setId(10L); competition.getTeams().add(team);
        when(teams.findById(7L)).thenReturn(Optional.of(team));
        when(competitions.findById(10L)).thenReturn(Optional.of(competition));
        es.codeurjc.betsphere.dto.TeamStatisticsDTO result = org.mapstruct.factory.Mappers.getMapper(es.codeurjc.betsphere.dto.TeamStatisticsMapper.class).toDTO(service.find(7L, 10L, 2026));
        assertThat(result.supported()).isFalse(); assertThat(result.goalsFor()).isNull();
        verifyNoInteractions(matches);
    }
}
