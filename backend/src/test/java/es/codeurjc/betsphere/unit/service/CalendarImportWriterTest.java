package es.codeurjc.betsphere.unit.service;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.Sport;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.importing.CalendarImportIssueReason;
import es.codeurjc.betsphere.model.importing.CalendarImportResult;
import es.codeurjc.betsphere.model.importing.ExternalMatchData;
import es.codeurjc.betsphere.model.importing.ExternalMatchStatus;
import es.codeurjc.betsphere.model.importing.ExternalTeamData;
import es.codeurjc.betsphere.model.importing.TeamResolutionResult;
import es.codeurjc.betsphere.model.importing.TeamResolutionStatus;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.service.CalendarImportWriter;
import es.codeurjc.betsphere.service.ExternalTeamService;
import es.codeurjc.betsphere.service.MatchService;

class CalendarImportWriterTest {

    private final ExternalCompetitionReferenceRepository mappings = mock(ExternalCompetitionReferenceRepository.class);
    private final ExternalMatchReferenceRepository references = mock(ExternalMatchReferenceRepository.class);
    private final MatchRepository matches = mock(MatchRepository.class);
    private final ExternalTeamService teams = mock(ExternalTeamService.class);
    private final MatchService matchService = mock(MatchService.class);
    private final CalendarImportWriter writer = new CalendarImportWriter(mappings, references, matches, teams, matchService, "Europe/Madrid");
    private final User author = new User();
    private final ExternalTeamData homeData = new ExternalTeamData("1", "Home", null, null);
    private final ExternalTeamData awayData = new ExternalTeamData("2", "Away", null, null);
    private Competition competition;
    private Team home;
    private Team away;

    @BeforeEach
    void setUp() {
        author.setId(1L);
        author.setUsername("admin");
        Sport sport = new Sport("Football", null);
        sport.setScoreRule(ScoreRule.FOOTBALL);
        competition = new Competition("League", "Spain", sport, null);
        competition.setId(10L);
        when(mappings.findByCompetitionIdForUpdate(10L))
                .thenReturn(Optional.of(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", competition)));
        home = new Team("Curated home", "Spain", null);
        home.setId(20L);
        away = new Team("Curated away", "Spain", null);
        away.setId(21L);
        when(teams.resolve(FOOTBALL_DATA, homeData, 10L)).thenReturn(new TeamResolutionResult(TeamResolutionStatus.LINKED, home, List.of()));
        when(teams.resolve(FOOTBALL_DATA, awayData, 10L)).thenReturn(new TeamResolutionResult(TeamResolutionStatus.LINKED, away, List.of()));
        when(matchService.create(any(), eq(author))).thenAnswer(invocation -> {
            Match match = invocation.getArgument(0);
            match.setId(50L);
            return match;
        });
    }

    @Test
    void createsAReferencedMatchWithLocalKickoffAndNoInventedOdds() {
        CalendarImportResult result = write(fixture(ExternalMatchStatus.SCHEDULED, null, null));

        assertThat(result.created()).isEqualTo(1);
        ArgumentCaptor<Match> requested = ArgumentCaptor.forClass(Match.class);
        verify(matchService).create(requested.capture(), eq(author));
        assertThat(requested.getValue().getMatchDate()).isEqualTo(LocalDateTime.of(2026, 12, 4, 21, 0));
        assertThat(requested.getValue().getHomeTeamRef()).isSameAs(home);
        assertThat(requested.getValue().getHomeOdds()).isNull();
        assertThat(requested.getValue().getScore()).isNull();
        ArgumentCaptor<ExternalMatchReference> reference = ArgumentCaptor.forClass(ExternalMatchReference.class);
        verify(references).saveAndFlush(reference.capture());
        assertThat(reference.getValue().getExternalId()).isEqualTo(100L);
        assertThat(reference.getValue().getMatch().getId()).isEqualTo(50L);
    }

    @Test
    void repeatingAnExistingFixtureDoesNotWriteOrChangeItsAuthor() {
        Match existing = existingMatch();
        CalendarImportResult result = write(fixture(ExternalMatchStatus.SCHEDULED, null, null));

        assertThat(result.unchanged()).isEqualTo(1);
        assertThat(existing.getLastModifiedBy()).isEqualTo("previous-admin");
        verifyNoInteractions(matchService);
        verify(references, never()).saveAndFlush(any());
    }

    @Test
    void changedKickoffPreservesLocalOddsAndUsesTheExistingMatchId() {
        Match existing = existingMatch();
        existing.setMatchDate(existing.getMatchDate().minusDays(1));

        assertThat(write(fixture(ExternalMatchStatus.SCHEDULED, null, null)).updated()).isEqualTo(1);

        ArgumentCaptor<Match> requested = ArgumentCaptor.forClass(Match.class);
        verify(matchService).update(eq(50L), requested.capture(), eq(author));
        assertThat(requested.getValue().getHomeOdds()).isEqualTo(2.4);
        assertThat(requested.getValue().getDrawOdds()).isEqualTo(3.2);
        assertThat(requested.getValue().getAwayOdds()).isEqualTo(4.1);
        verify(references, never()).saveAndFlush(any());
    }

    @Test
    void unresolvedTeamsReturnCandidateIdsAndDoNotCreateAMatch() {
        when(teams.resolve(FOOTBALL_DATA, homeData, 10L))
                .thenReturn(new TeamResolutionResult(TeamResolutionStatus.REVIEW_REQUIRED, null, List.of(home)));

        CalendarImportResult result = write(fixture(ExternalMatchStatus.SCHEDULED, null, null));

        assertThat(result.pending()).hasSize(1);
        assertThat(result.pending().getFirst().reason()).isEqualTo(CalendarImportIssueReason.TEAM_REVIEW_REQUIRED);
        assertThat(result.pending().getFirst().teams().getFirst().candidateTeamIds()).containsExactly(20L);
        verifyNoInteractions(matchService, references);
    }

    @Test
    void retriesOnlyCreateTheFixtureAfterBothTeamIdentitiesHaveBeenConfirmed() {
        when(teams.resolve(FOOTBALL_DATA, homeData, 10L))
                .thenReturn(new TeamResolutionResult(TeamResolutionStatus.REVIEW_REQUIRED, null, List.of(home)));
        when(teams.resolve(FOOTBALL_DATA, awayData, 10L))
                .thenReturn(new TeamResolutionResult(TeamResolutionStatus.REVIEW_REQUIRED, null, List.of(away)));
        assertThat(write(fixture(ExternalMatchStatus.SCHEDULED, null, null)).pending().getFirst().teams()).hasSize(2);

        when(teams.resolve(FOOTBALL_DATA, homeData, 10L))
                .thenReturn(new TeamResolutionResult(TeamResolutionStatus.LINKED, home, List.of()));
        CalendarImportResult partlyResolved = write(fixture(ExternalMatchStatus.SCHEDULED, null, null));
        assertThat(partlyResolved.pending().getFirst().teams()).extracting(review -> review.externalTeamId()).containsExactly("2");
        verifyNoInteractions(matchService, references);

        when(teams.resolve(FOOTBALL_DATA, awayData, 10L))
                .thenReturn(new TeamResolutionResult(TeamResolutionStatus.LINKED, away, List.of()));
        CalendarImportResult completed = write(fixture(ExternalMatchStatus.SCHEDULED, null, null));
        assertThat(completed.created()).isEqualTo(1);
        assertThat(completed.pending()).isEmpty();
        ArgumentCaptor<Match> requested = ArgumentCaptor.forClass(Match.class);
        verify(matchService).create(requested.capture(), eq(author));
        assertThat(requested.getValue().getHomeTeamRef()).isSameAs(home);
        assertThat(requested.getValue().getAwayTeamRef()).isSameAs(away);
    }

    @Test
    void providerStateOrScoreDoesNotOverwriteManualMatchOperations() {
        Match existing = existingMatch();
        existing.setGameStatus("PLAYING");
        existing.setScore(MatchScore.totals(2, 0));

        CalendarImportResult result = write(fixture(ExternalMatchStatus.PLAYING, 1, 0));

        assertThat(result.pending().getFirst().reason()).isEqualTo(CalendarImportIssueReason.PROTECTED_MATCH);
        assertThat(existing.getScore()).isEqualTo(MatchScore.totals(2, 0));
        assertThat(existing.getLastModifiedBy()).isEqualTo("previous-admin");
        verifyNoInteractions(matchService);
    }

    @Test
    void existingParticipantIdentityCannotBeReplaced() {
        Match existing = existingMatch();
        existing.setAwayTeamRef(home);

        assertThat(write(fixture(ExternalMatchStatus.SCHEDULED, null, null)).pending().getFirst().reason())
                .isEqualTo(CalendarImportIssueReason.IDENTITY_CONFLICT);
        verifyNoInteractions(matchService);
    }

    @ParameterizedTest
    @EnumSource(value = ExternalMatchStatus.class, names = {"SUSPENDED", "AWARDED"})
    void unsupportedDomainStatesStayPendingBeforeResolvingTeams(ExternalMatchStatus status) {
        assertThat(write(fixture(status, 1, 0)).pending().getFirst().reason())
                .isEqualTo(CalendarImportIssueReason.UNSUPPORTED_STATUS);
        verifyNoInteractions(teams, references, matchService);
    }

    @Test
    void missingKickoffAndIncompleteFinalScoresStayPending() {
        ExternalMatchData noDate = new ExternalMatchData(100L, "PD", 2026, null,
                ExternalMatchStatus.SCHEDULED, homeData, awayData, null, null);
        assertThat(write(noDate).pending().getFirst().reason()).isEqualTo(CalendarImportIssueReason.MISSING_KICKOFF);
        assertThat(write(fixture(ExternalMatchStatus.FINISHED, 1, null)).pending().getFirst().reason())
                .isEqualTo(CalendarImportIssueReason.INCOMPLETE_SCORE);
        verifyNoInteractions(teams, references, matchService);
    }

    @Test
    void completeHistoricalResultsArePassedThroughTheMatchDomainService() {
        assertThat(write(fixture(ExternalMatchStatus.FINISHED, 2, 1)).created()).isEqualTo(1);

        ArgumentCaptor<Match> requested = ArgumentCaptor.forClass(Match.class);
        verify(matchService).create(requested.capture(), eq(author));
        assertThat(requested.getValue().getScore()).isEqualTo(MatchScore.totals(2, 1));
        assertThat(requested.getValue().getGameStatus()).isEqualTo("FINISHED");
    }

    @Test
    void duplicateCalendarIdsAreRejectedBeforeAnyParticipantWrites() {
        ExternalMatchData fixture = fixture(ExternalMatchStatus.SCHEDULED, null, null);
        assertThatThrownBy(() -> writer.write(10L, null, 2026, List.of(fixture, fixture), author))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(teams, references, matchService);
    }

    @Test
    void changedMappingAbortsBeforeWritingAndMissingAuthorIsRejected() {
        assertThatThrownBy(() -> writer.write(10L, 99L, 2026, List.of(), author))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> writer.write(10L, null, 2026, List.of(), null))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(teams, references, matchService);
    }

    private CalendarImportResult write(ExternalMatchData fixture) {
        return writer.write(10L, null, 2026, List.of(fixture), author);
    }

    private ExternalMatchData fixture(ExternalMatchStatus status, Integer homeScore, Integer awayScore) {
        return new ExternalMatchData(100L, "PD", 2026, Instant.parse("2026-12-04T20:00:00Z"),
                status, homeData, awayData, homeScore, awayScore);
    }

    private Match existingMatch() {
        Match match = new Match();
        match.setId(50L);
        match.setCompetition(competition);
        match.setHomeTeamRef(home);
        match.setAwayTeamRef(away);
        match.setMatchDate(LocalDateTime.of(2026, 12, 4, 21, 0));
        match.setGameStatus("SCHEDULED");
        match.setSeason(2026);
        match.setHomeOdds(2.4);
        match.setDrawOdds(3.2);
        match.setAwayOdds(4.1);
        match.setLastModifiedBy("previous-admin");
        when(references.findMatchIdByProviderAndExternalId(FOOTBALL_DATA, 100L)).thenReturn(Optional.of(50L));
        when(matches.findByIdForUpdate(50L)).thenReturn(Optional.of(match));
        return match;
    }
}
