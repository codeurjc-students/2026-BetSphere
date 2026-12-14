package es.codeurjc.betsphere.unit.service;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.*;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import es.codeurjc.betsphere.model.*;
import es.codeurjc.betsphere.model.importing.*;
import es.codeurjc.betsphere.repository.*;
import es.codeurjc.betsphere.service.*;

class MatchSyncWriterTest {
    private final MatchRepository matches = mock(MatchRepository.class);
    private final ExternalMatchReferenceRepository references = mock(ExternalMatchReferenceRepository.class);
    private final ExternalCompetitionReferenceRepository competitions = mock(ExternalCompetitionReferenceRepository.class);
    private final ExternalTeamReferenceRepository teams = mock(ExternalTeamReferenceRepository.class);
    private final TeamRepository localTeams = mock(TeamRepository.class);
    private final CompetitionRepository localCompetitions = mock(CompetitionRepository.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-08T12:00:00Z"), ZoneOffset.UTC);
    private final MatchService domain = new MatchService(matches, localTeams, localCompetitions, clock, references, mock(TeamStatisticsService.class));
    private final MatchSyncWriter writer = new MatchSyncWriter(matches, references, competitions, teams, domain, clock);
    private final User author = new User();
    private Match match;
    private ExternalMatchReference reference;

    @BeforeEach
    void setUp() {
        author.setId(1L);
        author.setUsername("admin");
        Sport sport = new Sport("Football", null);
        sport.setScoreRule(ScoreRule.FOOTBALL);
        Competition competition = new Competition("La Liga", "Spain", sport, null);
        competition.setId(20L);
        Team home = new Team(); home.setId(30L); home.setName("Home");
        Team away = new Team(); away.setId(40L); away.setName("Away");
        competition.getTeams().add(home); competition.getTeams().add(away);
        match = new Match("Home", "Away", LocalDateTime.of(2026, 12, 8, 20, 0), 2.4, 3.2, 4.1, "SCHEDULED");
        match.setId(10L); match.setCompetition(competition); match.setHomeTeamRef(home); match.setAwayTeamRef(away);
        when(matches.findByIdForUpdate(10L)).thenReturn(Optional.of(match));
        when(matches.save(any())).thenAnswer(call -> call.getArgument(0));
        reference = new ExternalMatchReference(FOOTBALL_DATA, 700L, match);
        when(references.findByMatchId(10L)).thenReturn(Optional.of(reference));
        when(references.findSyncPausedByMatchId(10L)).thenAnswer(call -> Optional.of(reference.isSyncPaused()));
        when(competitions.findByCompetitionId(20L)).thenReturn(Optional.of(new ExternalCompetitionReference(FOOTBALL_DATA, "PD", competition)));
        when(teams.findByProviderAndTeamId(FOOTBALL_DATA, 30L)).thenReturn(Optional.of(new ExternalTeamReference(FOOTBALL_DATA, "301", home)));
        when(teams.findByProviderAndTeamId(FOOTBALL_DATA, 40L)).thenReturn(Optional.of(new ExternalTeamReference(FOOTBALL_DATA, "401", away)));
        when(localTeams.findById(30L)).thenReturn(Optional.of(home));
        when(localTeams.findById(40L)).thenReturn(Optional.of(away));
        when(localCompetitions.findById(20L)).thenReturn(Optional.of(competition));
    }

    @Test
    void updatesTheSameMatchThroughPlayingAndFinishedWithoutChangingItsCalendarOrOdds() {
        assertThat(sync(ExternalMatchStatus.PLAYING, 1, 0)).isEqualTo(MatchSyncOutcome.UPDATED);
        assertThat(match.getGameStatus()).isEqualTo("PLAYING");
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(1, 0));
        assertThat(sync(ExternalMatchStatus.FINISHED, 2, 1)).isEqualTo(MatchSyncOutcome.UPDATED);
        assertThat(match.getGameStatus()).isEqualTo("FINISHED");
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(2, 1));
        assertThat(match.getSeason()).isEqualTo(2026);
        assertThat(match.getFinishedAt()).isEqualTo(LocalDateTime.now(clock));
        assertThat(match.getId()).isEqualTo(10L);
        assertThat(match.getMatchDate()).isEqualTo(LocalDateTime.of(2026, 12, 8, 20, 0));
        assertThat(match.getHomeOdds()).isEqualTo(2.4);
        assertThat(match.getDrawOdds()).isEqualTo(3.2);
        assertThat(match.getAwayOdds()).isEqualTo(4.1);
        assertThat(match.getLastModifiedBy()).isEqualTo("admin");
        assertThat(reference.getLastSuccessfulSyncAt()).isEqualTo(clock.instant());
        verify(references, never()).save(any());
    }

    @Test
    void canReceiveTheFinalResultWithoutHavingObservedTheLiveMatch() {
        assertThat(sync(ExternalMatchStatus.FINISHED, 0, 0)).isEqualTo(MatchSyncOutcome.UPDATED);
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(0, 0));
    }

    @Test
    void repeatedDataDoesNotChangeTheModificationTimeOrWriteAgain() {
        sync(ExternalMatchStatus.FINISHED, 2, 1);
        LocalDateTime modified = match.getLastModifiedAt();
        reference.setLastSuccessfulSyncAt(clock.instant().minusSeconds(60));
        clearInvocations(matches);
        assertThat(sync(ExternalMatchStatus.FINISHED, 2, 1)).isEqualTo(MatchSyncOutcome.UNCHANGED);
        assertThat(match.getLastModifiedAt()).isEqualTo(modified);
        assertThat(reference.getLastSuccessfulSyncAt()).isEqualTo(clock.instant());
        verify(matches, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = ExternalMatchStatus.class, names = {"PLAYING", "FINISHED"})
    void incompleteScoresCannotEraseTheLastScoreOrFinishTheMatch(ExternalMatchStatus status) {
        match.setGameStatus("PLAYING"); match.setScore(MatchScore.totals(1, 0));
        assertThat(sync(status, 2, null)).isEqualTo(MatchSyncOutcome.INCOMPLETE_SCORE);
        assertThat(match.getGameStatus()).isEqualTo("PLAYING");
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(1, 0));
        assertThat(match.getFinishedAt()).isNull();
        verify(matches, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = ExternalMatchStatus.class, names = {"SUSPENDED", "AWARDED"})
    void unsupportedStatesLeaveTheMatchUntouched(ExternalMatchStatus status) {
        assertThat(sync(status, 2, 1)).isEqualTo(MatchSyncOutcome.UNSUPPORTED_STATUS);
        assertThat(match.getGameStatus()).isEqualTo("SCHEDULED");
        verify(matches, never()).save(any());
    }

    @Test
    void rejectsARegressiveStateWithoutChangingTheFinalScore() {
        match.setGameStatus("FINISHED"); match.setScore(MatchScore.totals(2, 1));
        assertThatThrownBy(() -> sync(ExternalMatchStatus.PLAYING, 1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThat(match.getGameStatus()).isEqualTo("FINISHED");
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(2, 1));
        verify(matches, never()).save(any());
    }

    @Test
    void rejectsAChangedMappingAndWrongParticipantsBeforeWriting() {
        assertThatThrownBy(() -> writer.write(10L, 999L, fixture(ExternalMatchStatus.PLAYING, 1, 0), author))
                .isInstanceOf(IllegalStateException.class);
        when(teams.findByProviderAndTeamId(FOOTBALL_DATA, 30L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> sync(ExternalMatchStatus.PLAYING, 1, 0)).isInstanceOf(IllegalStateException.class);
        assertThat(match.getGameStatus()).isEqualTo("SCHEDULED");
        verify(matches, never()).save(any());
    }

    @Test
    void rejectsAnotherCompetitionOrSportBeforeWriting() {
        when(competitions.findByCompetitionId(20L)).thenReturn(Optional.of(new ExternalCompetitionReference(FOOTBALL_DATA, "PL", match.getCompetition())));
        assertThatThrownBy(() -> sync(ExternalMatchStatus.PLAYING, 1, 0)).isInstanceOf(IllegalStateException.class);
        match.getCompetition().getSport().setScoreRule(ScoreRule.TENNIS);
        assertThatThrownBy(() -> sync(ExternalMatchStatus.PLAYING, 1, 0)).isInstanceOf(IllegalArgumentException.class);
        verify(matches, never()).save(any());
    }

    @Test
    void rejectsNegativeScoresAndMissingAuthorWithoutChangingTheMatch() {
        assertThatThrownBy(() -> sync(ExternalMatchStatus.PLAYING, -1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> writer.write(10L, null, fixture(ExternalMatchStatus.PLAYING, 1, 0), null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(match.getGameStatus()).isEqualTo("SCHEDULED");
        verify(matches, never()).save(any());
    }

    private MatchSyncOutcome sync(ExternalMatchStatus status, Integer home, Integer away) {
        return writer.write(10L, null, fixture(status, home, away), author).outcome();
    }

    @Test
    void pauseAfterHttpStartedProtectsManualCorrectionsUntilExplicitResume() {
        ExternalMatchReference reference = references.findByMatchId(10L).orElseThrow();
        Instant previousSync = clock.instant().minusSeconds(60);
        reference.setLastSuccessfulSyncAt(previousSync);
        reference.setSyncPaused(true);
        match.setGameStatus("PLAYING");
        match.setScore(MatchScore.totals(3, 2));
        assertThat(sync(ExternalMatchStatus.PLAYING, 1, 0)).isEqualTo(MatchSyncOutcome.PAUSED);
        assertThat(sync(ExternalMatchStatus.FINISHED, 2, 1)).isEqualTo(MatchSyncOutcome.PAUSED);
        assertThat(match.getGameStatus()).isEqualTo("PLAYING");
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(3, 2));
        assertThat(reference.getLastSuccessfulSyncAt()).isEqualTo(previousSync);
        verify(matches, never()).save(any());
        MatchSyncControlService controls = new MatchSyncControlService(matches, references, clock, "PT5M");
        controls.setPaused(10L, false);
        assertThat(sync(ExternalMatchStatus.PLAYING, 1, 0)).isEqualTo(MatchSyncOutcome.UPDATED);
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(1, 0));
        assertThat(reference.getLastSuccessfulSyncAt()).isEqualTo(clock.instant());
    }

    @ParameterizedTest
    @EnumSource(value = ExternalMatchStatus.class, names = {"PLAYING", "FINISHED", "SUSPENDED", "AWARDED"})
    void rejectedOrIncompleteDataCannotMakeThePreviousFeedLookFresh(ExternalMatchStatus status) {
        Instant previousSync = clock.instant().minusSeconds(60);
        reference.setLastSuccessfulSyncAt(previousSync);
        sync(status, null, null);
        assertThat(reference.getLastSuccessfulSyncAt()).isEqualTo(previousSync);
        verify(matches, never()).save(any());
    }

    @Test
    void checksTheCurrentDatabasePauseEvenWhenTheReferenceSnapshotIsNotPaused() {
        assertThat(references.findByMatchId(10L).orElseThrow().isSyncPaused()).isFalse();
        when(references.findSyncPausedByMatchId(10L)).thenReturn(Optional.of(true));
        assertThat(sync(ExternalMatchStatus.FINISHED, 2, 1)).isEqualTo(MatchSyncOutcome.PAUSED);
        assertThat(match.getGameStatus()).isEqualTo("SCHEDULED");
        verify(matches, never()).save(any());
    }

    private ExternalMatchData fixture(ExternalMatchStatus status, Integer home, Integer away) {
        return new ExternalMatchData(700L, "PD", 2026, Instant.parse("2026-12-08T20:00:00Z"), status,
                new ExternalTeamData("301", "Home", null, null), new ExternalTeamData("401", "Away", null, null), home, away);
    }

    @Test
    void automaticGoalsAndFinalResultsAreAttributedToTheProviderWithoutAnAdministratorAccount() {
        match.setLastModifiedById(99L);
        match.setLastModifiedBy("previous-admin");
        assertThat(writer.writeAutomatic(10L, null, fixture(ExternalMatchStatus.PLAYING, 1, 0)).outcome())
                .isEqualTo(MatchSyncOutcome.UPDATED);
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(1, 0));
        assertThat(match.getLastModifiedById()).isNull();
        assertThat(match.getLastModifiedBy()).isEqualTo("Football-Data");
        assertThat(writer.writeAutomatic(10L, null, fixture(ExternalMatchStatus.FINISHED, 2, 1)).outcome())
                .isEqualTo(MatchSyncOutcome.UPDATED);
        assertThat(match.getGameStatus()).isEqualTo("FINISHED");
        assertThat(reference.getLastSuccessfulSyncAt()).isEqualTo(clock.instant());
    }

    @Test
    void automaticProcessingCannotBypassThePause() {
        reference.setSyncPaused(true);
        assertThat(writer.writeAutomatic(10L, null, fixture(ExternalMatchStatus.PLAYING, 1, 0)).outcome())
                .isEqualTo(MatchSyncOutcome.PAUSED);
        assertThat(match.getGameStatus()).isEqualTo("SCHEDULED");
        verify(matches, never()).save(any());
    }

    @Test
    void scheduledCyclesApplyLiveGoalsAndStopQueryingOnceTheMatchIsFinished() {
        es.codeurjc.betsphere.client.footballdata.FootballDataClient client =
                mock(es.codeurjc.betsphere.client.footballdata.FootballDataClient.class);
        MatchSyncService synchronization = new MatchSyncService(references, client, writer);
        es.codeurjc.betsphere.config.MatchSyncProperties settings = new es.codeurjc.betsphere.config.MatchSyncProperties(
                Duration.ofMinutes(1), Duration.ofHours(2), Duration.ofHours(24), Duration.ofMinutes(5), 20, 2, ZoneId.of("Europe/Madrid"));
        Clock schedulerClock = mock(Clock.class);
        Instant firstTick = Instant.parse("2026-12-08T19:00:00Z");
        when(schedulerClock.instant()).thenReturn(firstTick);
        when(references.findEligibleMatchIds(any(), any(), any(), any(), anyLong(), any())).thenAnswer(call ->
                call.getArgument(4, Long.class) == 0L && !"FINISHED".equals(match.getGameStatus())
                        ? java.util.List.of(10L) : java.util.List.of());
        when(client.fetchMatches(java.util.List.of(700L))).thenReturn(
                java.util.List.of(fixture(ExternalMatchStatus.PLAYING, 1, 0)),
                java.util.List.of(fixture(ExternalMatchStatus.PLAYING, 2, 0)),
                java.util.List.of(fixture(ExternalMatchStatus.FINISHED, 2, 1)));
        MatchSyncScheduler scheduler = new MatchSyncScheduler(references, synchronization, settings, schedulerClock);

        scheduler.synchronizeEligible();
        assertThat(match.getGameStatus()).isEqualTo("PLAYING");
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(1, 0));
        when(schedulerClock.instant()).thenReturn(firstTick.plusSeconds(60));
        scheduler.synchronizeEligible();
        assertThat(match.getGameStatus()).isEqualTo("PLAYING");
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(2, 0));
        when(schedulerClock.instant()).thenReturn(firstTick.plusSeconds(120));
        scheduler.synchronizeEligible();
        assertThat(match.getGameStatus()).isEqualTo("FINISHED");
        assertThat(match.getScore()).isEqualTo(MatchScore.totals(2, 1));
        when(schedulerClock.instant()).thenReturn(firstTick.plusSeconds(180));
        scheduler.synchronizeEligible();
        verify(client, times(3)).fetchMatches(java.util.List.of(700L));
        verifyNoMoreInteractions(client);
    }
}
