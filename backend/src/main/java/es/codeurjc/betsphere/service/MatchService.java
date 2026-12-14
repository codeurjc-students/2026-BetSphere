package es.codeurjc.betsphere.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.TeamRepository;

@Service
public class MatchService {

    private static final Map<String, Set<String>> TRANSITIONS = Map.of(
            "SCHEDULED", Set.of("PLAYING", "LIVE", "FINISHED", "POSTPONED", "CANCELLED"),
            "PLAYING", Set.of("FINISHED", "POSTPONED", "CANCELLED"),
            "LIVE", Set.of("PLAYING", "FINISHED", "POSTPONED", "CANCELLED"),
            "POSTPONED", Set.of("SCHEDULED", "CANCELLED"),
            "FINISHED", Set.of(),
            "CANCELLED", Set.of());
    
    private final MatchRepository matchRepo;
    private final Clock clock;
    private final TeamRepository teamRepository;
    private final CompetitionRepository competitionRepository;
    private final ExternalMatchReferenceRepository externalReferences;
    private final TeamStatisticsService statistics;

    public MatchService(MatchRepository matchRepo, TeamRepository teamRepository,
            CompetitionRepository competitionRepository, Clock clock, ExternalMatchReferenceRepository externalReferences,
            TeamStatisticsService statistics) {
        this.matchRepo = matchRepo;
        this.clock = clock;
        this.teamRepository = teamRepository;
        this.competitionRepository = competitionRepository;
        this.externalReferences = externalReferences;
        this.statistics = statistics;
    }

    public List<Match> getAllMatches(){
        return matchRepo.findAll();
    }

    public Page<Match> getAllMatches(Pageable pageable) { return matchRepo.findAll(pageable); }

    public Page<Match> searchMatches(String query, String status, Pageable pageable) {
        return searchMatches(query, status, null, pageable);
    }

    public Page<Match> searchMatches(String query, String status, LocalDate date, Pageable pageable) {
        String team = query == null || query.isBlank() ? null : query.strip();
        String gameStatus = status == null || status.isBlank() ? null : status;
        if (team == null && gameStatus == null && date == null) {
            return getAllMatches(pageable);
        }
        LocalDateTime from = date == null ? null : date.atStartOfDay();
        LocalDateTime to = date == null ? null : date.plusDays(1).atStartOfDay();
        return matchRepo.search(team, gameStatus, from, to, pageable);
    }

    public List<Match> getMatchesByCompetition(Long competitionId) {
        if (!competitionRepository.existsById(competitionId)) {
            throw new NoSuchElementException("Competition not found.");
        }
        return matchRepo.findByCompetitionId(competitionId);
    }

    public Match getMatch(Long id) {
        return matchRepo.findById(id).orElseThrow(() -> new NoSuchElementException("Match not found"));
    }

    @Transactional
    public Match create(Match match, User author) {
        requireAuthor(author);
        match.setId(null);
        assignRelationships(match);
        if (match.getScore() != null) requireScoreEditing(match.getGameStatus());
        match.setBestOfSets(match.getEffectiveBestOfSets());
        validate(match);
        applyStatus(match, match.getGameStatus(), true);
        markModified(match, author);
        Match saved = matchRepo.save(match);
        statistics.synchronize(saved);
        return saved;
    }

    @Transactional
    public Match update(Long id, Match data, User author) {
        requireAuthor(author);
        return updateDetails(id, data, author, false);
    }

    /** Internal provider path: automatic changes must not impersonate an administrator. */
    @Transactional
    public Match updateFromProvider(Long id, Match data) {
        return updateDetails(id, data, null, true);
    }

    private Match updateDetails(Long id, Match data, User author, boolean fromProvider) {
        Match match = getMatchForUpdate(id);
        assignRelationships(data);
        if (data.getSeason() == null && match.getCompetition() != null
                && match.getCompetition().getId().equals(data.getCompetition().getId())) {
            data.setSeason(match.getSeason());
        }
        if (!fromProvider && !Objects.equals(match.getSeason(), data.getSeason())
                && externalReferences.findByMatchId(id).isPresent()) {
            throw new IllegalArgumentException("An imported match cannot change its verified season.");
        }
        if (data.getScore() != null && !Objects.equals(data.getScore(), match.getScore())) {
            requireScoreEditing(data.getGameStatus() == null ? match.getGameStatus() : data.getGameStatus());
        }
        if (match.getScore() != null
                && (match.getHomeTeamRef() == null || match.getAwayTeamRef() == null || match.getCompetition() == null
                || !match.getHomeTeamRef().getId().equals(data.getHomeTeamRef().getId())
                || !match.getAwayTeamRef().getId().equals(data.getAwayTeamRef().getId())
                || !match.getCompetition().getId().equals(data.getCompetition().getId()))) {
            throw new IllegalArgumentException("A scored match cannot change its participants or competition.");
        }
        data.setScore(data.getScore() == null ? match.getScore() : data.getScore());
        if (data.getBestOfSets() == null) {
            Integer format = match.getCompetition() != null
                    && match.getCompetition().getId().equals(data.getCompetition().getId())
                    ? match.getEffectiveBestOfSets() : data.getEffectiveBestOfSets();
            data.setBestOfSets(format);
        }
        if (match.getScore() != null
                && !Objects.equals(data.getBestOfSets(), match.getEffectiveBestOfSets())) {
            throw new IllegalArgumentException("The tennis format cannot change after scoring has started.");
        }
        if ("CANCELLED".equals(match.getGameStatus()) && !Objects.equals(data.getScore(), match.getScore())) {
            throw new IllegalArgumentException("A cancelled match cannot change its score.");
        }
        if (data.getGameStatus() == null) {
            data.setGameStatus(match.getGameStatus());
        }
        validate(data);
        validateTransition(match.getGameStatus(), data.getGameStatus());
        // Validate the new result before modifying the managed match.
        applyStatus(data, data.getGameStatus(), !data.getGameStatus().equals(match.getGameStatus()));
        if (sameDetails(match, data)) return match;
        match.setHomeTeamRef(data.getHomeTeamRef());
        match.setAwayTeamRef(data.getAwayTeamRef());
        match.setCompetition(data.getCompetition());
        match.setSeason(data.getSeason());
        match.setMatchDate(data.getMatchDate());
        match.setHomeOdds(data.getHomeOdds());
        match.setDrawOdds(data.getDrawOdds());
        match.setAwayOdds(data.getAwayOdds());
        match.setGameStatus(data.getGameStatus());
        match.setScore(data.getScore());
        match.setBestOfSets(data.getEffectiveBestOfSets());
        if (data.getFinishedAt() != null) {
            match.setFinishedAt(data.getFinishedAt());
        }
        if (fromProvider) {
            match.setLastModifiedById(null);
            match.setLastModifiedBy("Football-Data");
            match.setLastModifiedAt(LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS));
        } else {
            markModified(match, author);
        }
        statistics.synchronize(match);
        return matchRepo.save(match);
    }

    @Transactional
    public Match updateScore(Long id, MatchScore score, Integer bestOfSets, User author) {
        requireAuthor(author);
        Match match = getMatchForUpdate(id);
        if (score == null) {
            throw new IllegalArgumentException("A score is required.");
        }
        requireScoreEditing(match.getGameStatus());
        Integer format = bestOfSets == null ? match.getEffectiveBestOfSets() : bestOfSets;
        if (match.getScore() != null && !Objects.equals(format, match.getEffectiveBestOfSets())) {
            throw new IllegalArgumentException("The tennis format cannot change after scoring has started.");
        }
        validateScore(match, score, format, match.getGameStatus());
        MatchScore previousScore = match.getScore();
        boolean changed = !Objects.equals(previousScore, score) || !Objects.equals(match.getEffectiveBestOfSets(), format);
        match.setBestOfSets(format);
        match.setScore(score);
        if (changed) markModified(match, author);
        statistics.synchronize(match);
        return matchRepo.save(match);
    }

    @Transactional
    public Match updateStatus(Long id, String status, User author) {
        requireAuthor(author);
        Match match = getMatchForUpdate(id);
        String previousStatus = match.getGameStatus();
        MatchScore previousScore = match.getScore();
        validateTransition(match.getGameStatus(), status);
        applyStatus(match, status, !status.equals(match.getGameStatus()));
        if (!Objects.equals(previousStatus, status) || !Objects.equals(previousScore, match.getScore())) {
            markModified(match, author);
        }
        statistics.synchronize(match);
        return matchRepo.save(match);
    }

    /** Verified import/synchronization metadata; does not overwrite administrator score or audit fields. */
    @Transactional
    public void recoverImportedSeason(Long id, int season) {
        es.codeurjc.betsphere.model.TeamStatistics.validateSeason(season);
        Match match = getMatchForUpdate(id);
        if (match.getSeason() != null && match.getSeason() != season) {
            throw new IllegalArgumentException("Imported season conflicts with the saved season.");
        }
        match.setSeason(season);
        statistics.synchronize(match);
    }

    private Match getMatchForUpdate(Long id) {
        return matchRepo.findByIdForUpdate(id)
                .orElseThrow(() -> new NoSuchElementException("Match not found"));
    }

    private void requireAuthor(User author) {
        if (author == null || author.getId() == null || author.getUsername() == null || author.getUsername().isBlank()) {
            throw new IllegalArgumentException("An identified administrator is required to modify a match.");
        }
    }

    private void markModified(Match match, User author) {
        match.setLastModifiedById(author.getId());
        match.setLastModifiedBy(author.getUsername());
        match.setLastModifiedAt(LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS));
    }

    private boolean sameDetails(Match current, Match requested) {
        return Objects.equals(current.getSeason(), requested.getSeason())
                && Objects.equals(current.getHomeTeamRef() == null ? null : current.getHomeTeamRef().getId(), requested.getHomeTeamRef().getId())
                && Objects.equals(current.getAwayTeamRef() == null ? null : current.getAwayTeamRef().getId(), requested.getAwayTeamRef().getId())
                && Objects.equals(current.getCompetition() == null ? null : current.getCompetition().getId(), requested.getCompetition().getId())
                && Objects.equals(current.getMatchDate(), requested.getMatchDate())
                && Objects.equals(current.getHomeOdds(), requested.getHomeOdds())
                && Objects.equals(current.getDrawOdds(), requested.getDrawOdds())
                && Objects.equals(current.getAwayOdds(), requested.getAwayOdds())
                && Objects.equals(current.getGameStatus(), requested.getGameStatus())
                && Objects.equals(current.getScore(), requested.getScore())
                && Objects.equals(current.getEffectiveBestOfSets(), requested.getEffectiveBestOfSets());
    }

    private void requireScoreEditing(String status) {
        if (!"PLAYING".equals(status) && !"LIVE".equals(status) && !"FINISHED".equals(status)) {
            throw new IllegalArgumentException("Scores can only be edited for live or finished matches.");
        }
    }

    private void validateTransition(String current, String requested) {
        if (!TRANSITIONS.containsKey(requested == null ? "" : requested)) {
            throw new IllegalArgumentException("Unknown match status.");
        }
        if (!requested.equals(current) && !TRANSITIONS.getOrDefault(current, Set.of()).contains(requested)) {
            throw new IllegalArgumentException("Invalid match status transition.");
        }
    }

    private void applyStatus(Match match, String status, boolean changed) {
        if (!TRANSITIONS.containsKey(status == null ? "" : status)) {
            throw new IllegalArgumentException("Unknown match status.");
        }
        MatchScore score = match.getScore();
        if (score == null && ("PLAYING".equals(status) || "LIVE".equals(status))) {
            ScoreRule rule = scoreRule(match);
            score = rule == ScoreRule.TENNIS
                    ? MatchScore.bySets(List.of(new MatchScore.SetScore(0, 0, false)))
                    : MatchScore.totals(0, 0);
        }
        if (changed && "FINISHED".equals(status) && score == null) {
            throw new IllegalArgumentException("A final score is required to finish a match.");
        }
        if (score != null) {
            validateScore(match, score, match.getEffectiveBestOfSets(), status);
            match.setBestOfSets(match.getEffectiveBestOfSets());
        }
        match.setScore(score);
        match.setGameStatus(status);
        if (changed && "FINISHED".equals(status)) {
            match.setFinishedAt(LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS));
        }
    }

    private void validateScore(Match match, MatchScore score, Integer bestOfSets, String status) {
        ScoreRule rule = scoreRule(match);
        if (rule != ScoreRule.TENNIS && bestOfSets != null) {
            throw new IllegalArgumentException("Only tennis matches can configure a number of sets.");
        }
        rule.validate(score, "FINISHED".equals(status), bestOfSets);
    }

    private ScoreRule scoreRule(Match match) {
        if (match.getCompetition() == null || match.getCompetition().getSport() == null
                || match.getCompetition().getSport().getScoreRule() == null) {
            throw new IllegalArgumentException("The sport must have a configured score rule.");
        }
        return match.getCompetition().getSport().getScoreRule();
    }

    @Transactional
    public void delete(Long id) {
        Match match = getMatchForUpdate(id);
        statistics.remove(match);
        externalReferences.deleteByMatchId(id);
        matchRepo.delete(match);
    }

    private void validate(Match match) {
        if (match.getHomeTeamRef() == null || match.getAwayTeamRef() == null || match.getCompetition() == null) {
            throw new IllegalArgumentException("Home team, away team and competition are required.");
        }
        if (match.getHomeTeamRef().getId().equals(match.getAwayTeamRef().getId())) {
            throw new IllegalArgumentException("A team cannot play against itself.");
        }
        boolean homeIsInCompetition = match.getCompetition().getTeams().stream()
                .anyMatch(team -> team.getId().equals(match.getHomeTeamRef().getId()));
        boolean awayIsInCompetition = match.getCompetition().getTeams().stream()
                .anyMatch(team -> team.getId().equals(match.getAwayTeamRef().getId()));
        if (!homeIsInCompetition || !awayIsInCompetition) {
            throw new IllegalArgumentException("Both teams must belong to the match competition.");
        }
        if (match.getMatchDate() == null) {
            throw new IllegalArgumentException("Match date is required.");
        }
        if (match.getBestOfSets() != null
                && match.getCompetition().getSport().getScoreRule() != ScoreRule.TENNIS) {
            throw new IllegalArgumentException("Only tennis matches can configure a number of sets.");
        }
        match.validateScore();
    }

    private void assignRelationships(Match match) {
        if (match.getHomeTeamRef() == null || match.getHomeTeamRef().getId() == null
                || match.getAwayTeamRef() == null || match.getAwayTeamRef().getId() == null
                || match.getCompetition() == null || match.getCompetition().getId() == null) {
            throw new IllegalArgumentException("Home team, away team and competition IDs are required.");
        }
        Team home = teamRepository.findById(match.getHomeTeamRef().getId()).orElseThrow(() -> new NoSuchElementException("Home team not found."));
        Team away = teamRepository.findById(match.getAwayTeamRef().getId()).orElseThrow(() -> new NoSuchElementException("Away team not found."));
        Competition competition = competitionRepository.findById(match.getCompetition().getId())
                .orElseThrow(() -> new NoSuchElementException("Competition not found."));
        match.setHomeTeamRef(home);
        match.setAwayTeamRef(away);
        match.setCompetition(competition);
    }

}
