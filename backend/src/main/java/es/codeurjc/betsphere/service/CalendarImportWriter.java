package es.codeurjc.betsphere.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.importing.CalendarImportIssue;
import es.codeurjc.betsphere.model.importing.CalendarImportIssueReason;
import es.codeurjc.betsphere.model.importing.CalendarImportResult;
import es.codeurjc.betsphere.model.importing.ExternalMatchData;
import es.codeurjc.betsphere.model.importing.ExternalMatchStatus;
import es.codeurjc.betsphere.model.importing.ExternalTeamData;
import es.codeurjc.betsphere.model.importing.TeamImportReview;
import es.codeurjc.betsphere.model.importing.TeamResolutionResult;
import es.codeurjc.betsphere.model.importing.TeamResolutionStatus;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;

/** Transactional database phase, separate from the service that performs the HTTP request. */
@Service
public class CalendarImportWriter {

    private final ExternalCompetitionReferenceRepository competitionReferences;
    private final ExternalMatchReferenceRepository matchReferences;
    private final MatchRepository matches;
    private final ExternalTeamService teamService;
    private final MatchService matchService;
    private final ZoneId matchZone;

    public CalendarImportWriter(ExternalCompetitionReferenceRepository competitionReferences,
            ExternalMatchReferenceRepository matchReferences, MatchRepository matches,
            ExternalTeamService teamService, MatchService matchService,
            @Value("${betsphere.import.match-zone:Europe/Madrid}") String matchZone) {
        this.competitionReferences = competitionReferences;
        this.matchReferences = matchReferences;
        this.matches = matches;
        this.teamService = teamService;
        this.matchService = matchService;
        this.matchZone = ZoneId.of(matchZone);
    }

    @Transactional
    public CalendarImportResult write(Long competitionId, Long expectedMappingId, int season,
            List<ExternalMatchData> calendar, User author) {
        if (author == null || author.getId() == null || author.getUsername() == null || author.getUsername().isBlank()) {
            throw new IllegalArgumentException("An identified administrator is required to import a calendar.");
        }
        ExternalCompetitionReference mapping = competitionReferences.findByCompetitionIdForUpdate(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition has no external mapping."));
        if (!Objects.equals(mapping.getId(), expectedMappingId)
                || mapping.getProvider() != SportsDataProvider.FOOTBALL_DATA
                || mapping.getCompetition().getSport() == null
                || mapping.getCompetition().getSport().getScoreRule() != ScoreRule.FOOTBALL) {
            throw new IllegalStateException("Competition mapping changed while retrieving the calendar. Retry the import.");
        }
        validateCalendar(calendar, mapping.getCompetitionCode(), season);
        Competition competition = mapping.getCompetition();
        int created = 0;
        int updated = 0;
        int unchanged = 0;
        List<CalendarImportIssue> pending = new ArrayList<>();
        for (ExternalMatchData fixture : calendar) {
            CalendarImportIssueReason issue = missingData(fixture);
            if (issue != null) {
                pending.add(new CalendarImportIssue(fixture.externalId(), issue, List.of()));
                continue;
            }
            TeamResolutionResult home = teamService.resolve(mapping.getProvider(), fixture.homeTeam(), competitionId);
            TeamResolutionResult away = teamService.resolve(mapping.getProvider(), fixture.awayTeam(), competitionId);
            List<TeamImportReview> reviews = new ArrayList<>();
            addReview(reviews, fixture.homeTeam(), home);
            addReview(reviews, fixture.awayTeam(), away);
            if (!reviews.isEmpty()) {
                pending.add(new CalendarImportIssue(fixture.externalId(),
                        CalendarImportIssueReason.TEAM_REVIEW_REQUIRED, reviews));
                continue;
            }
            if (home.team().getId().equals(away.team().getId())) {
                pending.add(new CalendarImportIssue(fixture.externalId(), CalendarImportIssueReason.IDENTITY_CONFLICT, List.of()));
                continue;
            }
            Optional<Long> existingId = matchReferences.findMatchIdByProviderAndExternalId(mapping.getProvider(), fixture.externalId());
            LocalDateTime kickoff = LocalDateTime.ofInstant(fixture.kickoff(), matchZone);
            if (existingId.isEmpty()) {
                Match match = matchService.create(newMatch(fixture, competition, home.team(), away.team(), kickoff), author);
                matchReferences.saveAndFlush(new ExternalMatchReference(mapping.getProvider(), fixture.externalId(), match));
                created++;
                continue;
            }
            // Read only the ID above, then lock the match before loading its editable data.
            Match existing = matches.findByIdForUpdate(existingId.get())
                    .orElseThrow(() -> new NoSuchElementException("Imported match no longer exists."));
            if (existing.getCompetition() == null || !existing.getCompetition().getId().equals(competitionId)
                    || existing.getHomeTeamRef() == null || existing.getAwayTeamRef() == null
                    || !existing.getHomeTeamRef().getId().equals(home.team().getId())
                    || !existing.getAwayTeamRef().getId().equals(away.team().getId())
                    || (existing.getSeason() != null && existing.getSeason() != season)) {
                pending.add(new CalendarImportIssue(fixture.externalId(), CalendarImportIssueReason.IDENTITY_CONFLICT, List.of()));
                continue;
            }
            boolean recoveredSeason = existing.getSeason() == null;
            if (recoveredSeason) matchService.recoverImportedSeason(existing.getId(), season);
            issue = updateConflict(existing, fixture, competition, home.team(), away.team(), kickoff);
            if (issue != null) {
                pending.add(new CalendarImportIssue(fixture.externalId(), issue, List.of()));
            } else if (Objects.equals(existing.getMatchDate(), kickoff)) {
                if (recoveredSeason) updated++;
                else unchanged++;
            } else {
                Match requested = newMatch(fixture, competition, home.team(), away.team(), kickoff);
                requested.setHomeOdds(existing.getHomeOdds());
                requested.setDrawOdds(existing.getDrawOdds());
                requested.setAwayOdds(existing.getAwayOdds());
                requested.setScore(existing.getScore());
                requested.setGameStatus(existing.getGameStatus());
                requested.setBestOfSets(existing.getBestOfSets());
                matchService.update(existing.getId(), requested, author);
                updated++;
            }
        }
        return new CalendarImportResult(competitionId, season, created, updated, unchanged, pending);
    }

    private void validateCalendar(List<ExternalMatchData> calendar, String competitionCode, int season) {
        if (calendar == null || season < 1000 || season > 9999) {
            throw new IllegalArgumentException("Calendar and a four-digit season starting year are required.");
        }
        Set<Long> identifiers = new HashSet<>();
        for (ExternalMatchData fixture : calendar) {
            if (fixture == null || fixture.externalId() == null || fixture.externalId() <= 0
                    || !competitionCode.equals(fixture.competitionCode()) || season != fixture.season()
                    || fixture.status() == null || fixture.homeTeam() == null || fixture.awayTeam() == null
                    || fixture.homeTeam().externalId().equals(fixture.awayTeam().externalId())
                    || !identifiers.add(fixture.externalId())
                    || (fixture.homeScore() != null && fixture.homeScore() < 0)
                    || (fixture.awayScore() != null && fixture.awayScore() < 0)) {
                throw new IllegalArgumentException("Calendar contains inconsistent fixture identities or data.");
            }
        }
    }

    private CalendarImportIssueReason missingData(ExternalMatchData fixture) {
        if (fixture.kickoff() == null) return CalendarImportIssueReason.MISSING_KICKOFF;
        if (fixture.status() == ExternalMatchStatus.SUSPENDED || fixture.status() == ExternalMatchStatus.AWARDED) {
            return CalendarImportIssueReason.UNSUPPORTED_STATUS;
        }
        if ((fixture.status() == ExternalMatchStatus.PLAYING || fixture.status() == ExternalMatchStatus.FINISHED)
                && (fixture.homeScore() == null || fixture.awayScore() == null)) {
            return CalendarImportIssueReason.INCOMPLETE_SCORE;
        }
        return null;
    }

    private void addReview(List<TeamImportReview> reviews, ExternalTeamData incoming, TeamResolutionResult resolution) {
        if (resolution.status() == TeamResolutionStatus.REVIEW_REQUIRED) {
            reviews.add(new TeamImportReview(incoming.externalId(), incoming.name(),
                    resolution.candidates().stream().map(Team::getId).toList()));
        }
    }

    private Match newMatch(ExternalMatchData fixture, Competition competition, Team home, Team away, LocalDateTime kickoff) {
        Match match = new Match();
        match.setCompetition(competition);
        match.setHomeTeamRef(home);
        match.setAwayTeamRef(away);
        match.setMatchDate(kickoff);
        match.setSeason(fixture.season());
        match.setGameStatus(fixture.status().name());
        if (fixture.status() == ExternalMatchStatus.PLAYING || fixture.status() == ExternalMatchStatus.FINISHED) {
            match.setScore(MatchScore.totals(fixture.homeScore(), fixture.awayScore()));
        }
        return match;
    }

    private CalendarImportIssueReason updateConflict(Match existing, ExternalMatchData fixture,
            Competition competition, Team home, Team away, LocalDateTime kickoff) {
        if (existing.getCompetition() == null || !existing.getCompetition().getId().equals(competition.getId())
                || existing.getHomeTeamRef() == null || existing.getAwayTeamRef() == null
                || !existing.getHomeTeamRef().getId().equals(home.getId())
                || !existing.getAwayTeamRef().getId().equals(away.getId())) {
            return CalendarImportIssueReason.IDENTITY_CONFLICT;
        }
        String currentStatus = "LIVE".equals(existing.getGameStatus()) ? "PLAYING" : existing.getGameStatus();
        if (!Objects.equals(currentStatus, fixture.status().name())) {
            return CalendarImportIssueReason.PROTECTED_MATCH;
        }
        if ((fixture.status() == ExternalMatchStatus.PLAYING || fixture.status() == ExternalMatchStatus.FINISHED)
                && !Objects.equals(existing.getScore(), MatchScore.totals(fixture.homeScore(), fixture.awayScore()))) {
            return CalendarImportIssueReason.PROTECTED_MATCH;
        }
        if (!Objects.equals(existing.getMatchDate(), kickoff)
                && (!Set.of("SCHEDULED", "POSTPONED").contains(currentStatus) || existing.getScore() != null)) {
            return CalendarImportIssueReason.PROTECTED_MATCH;
        }
        return null;
    }
}
