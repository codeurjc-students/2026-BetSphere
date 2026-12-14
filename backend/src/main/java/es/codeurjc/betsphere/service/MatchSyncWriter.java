package es.codeurjc.betsphere.service;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.time.Clock;
import java.time.temporal.ChronoUnit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.importing.ExternalMatchData;
import es.codeurjc.betsphere.model.importing.ExternalMatchStatus;
import es.codeurjc.betsphere.model.importing.MatchSyncOutcome;
import es.codeurjc.betsphere.model.importing.MatchSyncResult;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalTeamReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;

/** Database phase shared by manual and scheduled synchronization, after the provider request completes. */
@Service
public class MatchSyncWriter {
    private final MatchRepository matches;
    private final ExternalMatchReferenceRepository references;
    private final ExternalCompetitionReferenceRepository competitions;
    private final ExternalTeamReferenceRepository teams;
    private final MatchService matchService;
    private final Clock clock;

    public MatchSyncWriter(MatchRepository matches, ExternalMatchReferenceRepository references,
            ExternalCompetitionReferenceRepository competitions, ExternalTeamReferenceRepository teams,
            MatchService matchService, Clock clock) {
        this.matches = matches;
        this.references = references;
        this.competitions = competitions;
        this.teams = teams;
        this.matchService = matchService;
        this.clock = clock;
    }

    @Transactional
    public MatchSyncResult write(Long matchId, Long expectedReferenceId, ExternalMatchData incoming, User author) {
        if (author == null || author.getId() == null || author.getUsername() == null || author.getUsername().isBlank()) {
            throw new IllegalArgumentException("An identified administrator is required.");
        }
        return apply(matchId, expectedReferenceId, incoming, author, false);
    }

    @Transactional
    public MatchSyncResult writeAutomatic(Long matchId, Long expectedReferenceId, ExternalMatchData incoming) {
        return apply(matchId, expectedReferenceId, incoming, null, true);
    }

    private MatchSyncResult apply(Long matchId, Long expectedReferenceId, ExternalMatchData incoming,
            User author, boolean automatic) {
        Match current = matches.findByIdForUpdate(matchId)
                .orElseThrow(() -> new NoSuchElementException("Match no longer exists."));
        ExternalMatchReference reference = references.findByMatchId(matchId)
                .orElseThrow(() -> new IllegalStateException("Match mapping changed during synchronization."));
        if (incoming == null || !Objects.equals(reference.getId(), expectedReferenceId)
                || reference.getProvider() != SportsDataProvider.FOOTBALL_DATA
                || !Objects.equals(reference.getExternalId(), incoming.externalId())) {
            throw new IllegalStateException("Match mapping changed during synchronization.");
        }
        boolean paused = references.findSyncPausedByMatchId(matchId)
                .orElseThrow(() -> new IllegalStateException("Match mapping changed during synchronization."));
        if (paused) return new MatchSyncResult(matchId, MatchSyncOutcome.PAUSED);
        validateIdentity(current, incoming);
        if (incoming.status() == null) throw new IllegalArgumentException("A provider status is required.");
        if (incoming.status() == ExternalMatchStatus.SUSPENDED || incoming.status() == ExternalMatchStatus.AWARDED) {
            return new MatchSyncResult(matchId, MatchSyncOutcome.UNSUPPORTED_STATUS);
        }
        boolean scored = incoming.status() == ExternalMatchStatus.PLAYING || incoming.status() == ExternalMatchStatus.FINISHED;
        if (scored && (incoming.homeScore() == null || incoming.awayScore() == null)) {
            return new MatchSyncResult(matchId, MatchSyncOutcome.INCOMPLETE_SCORE);
        }
        MatchScore score = scored ? MatchScore.totals(incoming.homeScore(), incoming.awayScore()) : current.getScore();
        String status = incoming.status().name();
        if (status.equals(current.getGameStatus()) && Objects.equals(score, current.getScore())) {
            matchService.recoverImportedSeason(matchId, incoming.season());
            reference.setLastSuccessfulSyncAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
            return new MatchSyncResult(matchId, MatchSyncOutcome.UNCHANGED);
        }
        // Use the domain service to validate score and transition together before changing the managed entity.
        Match requested = new Match();
        requested.setCompetition(current.getCompetition());
        requested.setHomeTeamRef(current.getHomeTeamRef());
        requested.setAwayTeamRef(current.getAwayTeamRef());
        requested.setMatchDate(current.getMatchDate());
        requested.setHomeOdds(current.getHomeOdds());
        requested.setDrawOdds(current.getDrawOdds());
        requested.setAwayOdds(current.getAwayOdds());
        requested.setBestOfSets(current.getBestOfSets());
        requested.setGameStatus(status);
        requested.setSeason(current.getSeason());
        requested.setScore(score);
        if (automatic) {
            matchService.updateFromProvider(matchId, requested);
        } else {
            matchService.update(matchId, requested, author);
        }
        matchService.recoverImportedSeason(matchId, incoming.season());
        reference.setLastSuccessfulSyncAt(clock.instant().truncatedTo(ChronoUnit.MICROS));
        return new MatchSyncResult(matchId, MatchSyncOutcome.UPDATED);
    }

    private void validateIdentity(Match match, ExternalMatchData incoming) {
        es.codeurjc.betsphere.model.TeamStatistics.validateSeason(incoming.season());
        if (match.getSeason() != null && match.getSeason() != incoming.season()) {
            throw new IllegalStateException("Provider season does not match the saved season.");
        }
        if (match.getCompetition() == null || match.getCompetition().getSport() == null
                || match.getCompetition().getSport().getScoreRule() != ScoreRule.FOOTBALL) {
            throw new IllegalArgumentException("Synchronization requires a football match.");
        }
        ExternalCompetitionReference competition = competitions.findByCompetitionId(match.getCompetition().getId())
                .orElseThrow(() -> new IllegalStateException("Competition mapping is missing."));
        if (competition.getProvider() != SportsDataProvider.FOOTBALL_DATA
                || !Objects.equals(competition.getCompetitionCode(), incoming.competitionCode())
                || incoming.homeTeam() == null || incoming.awayTeam() == null
                || !matchesTeam(match.getHomeTeamRef(), incoming.homeTeam().externalId())
                || !matchesTeam(match.getAwayTeamRef(), incoming.awayTeam().externalId())) {
            throw new IllegalStateException("The feed competition or participants do not match the local fixture.");
        }
    }

    private boolean matchesTeam(Team team, String externalId) {
        return team != null && teams.findByProviderAndTeamId(SportsDataProvider.FOOTBALL_DATA, team.getId())
                .map(reference -> reference.getExternalId().equals(externalId)).orElse(false);
    }
}
