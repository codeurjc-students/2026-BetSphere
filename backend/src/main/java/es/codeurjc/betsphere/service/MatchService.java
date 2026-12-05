package es.codeurjc.betsphere.service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.MatchScore;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.repository.MatchRepository;
import java.util.NoSuchElementException;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.Competition;
import org.springframework.transaction.annotation.Transactional;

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
    private final TeamRepository teamRepository;
    private final CompetitionRepository competitionRepository;

    public MatchService(MatchRepository matchRepo, TeamRepository teamRepository, CompetitionRepository competitionRepository){
        this.matchRepo = matchRepo;
        this.teamRepository = teamRepository;
        this.competitionRepository = competitionRepository;
    }

    public List<Match> getAllMatches(){
        return matchRepo.findAll();
    }

    public Page<Match> getAllMatches(Pageable pageable) { return matchRepo.findAll(pageable); }

    public Page<Match> searchMatches(String query, String status, Pageable pageable) {
        String team = query == null || query.isBlank() ? null : query.strip();
        String gameStatus = status == null || status.isBlank() ? null : status;
        if (team == null && gameStatus == null) {
            return getAllMatches(pageable);
        }
        LocalDateTime fromDate = "SCHEDULED".equals(gameStatus) ? LocalDateTime.now(ZoneId.systemDefault()) : null;
        return matchRepo.search(team, gameStatus, fromDate, pageable);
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
    public Match create(Match match) {
        match.setId(null);
        assignRelationships(match);
        match.setBestOfSets(match.getEffectiveBestOfSets());
        validate(match);
        applyStatus(match, match.getGameStatus(), true);
        return matchRepo.save(match);
    }

    @Transactional
    public Match update(Long id, Match data) {
        Match match = getMatchForUpdate(id);
        assignRelationships(data);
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
        match.setHomeTeamRef(data.getHomeTeamRef());
        match.setAwayTeamRef(data.getAwayTeamRef());
        match.setCompetition(data.getCompetition());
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
        return matchRepo.save(match);
    }

    @Transactional
    public Match updateScore(Long id, MatchScore score, Integer bestOfSets) {
        Match match = getMatchForUpdate(id);
        if (score == null || "CANCELLED".equals(match.getGameStatus())) {
            throw new IllegalArgumentException("A score is required for a match that has not been cancelled.");
        }
        Integer format = bestOfSets == null ? match.getEffectiveBestOfSets() : bestOfSets;
        if (match.getScore() != null && !Objects.equals(format, match.getEffectiveBestOfSets())) {
            throw new IllegalArgumentException("The tennis format cannot change after scoring has started.");
        }
        validateScore(match, score, format, match.getGameStatus());
        match.setBestOfSets(format);
        match.setScore(score);
        return matchRepo.save(match);
    }

    @Transactional
    public Match updateStatus(Long id, String status) {
        Match match = getMatchForUpdate(id);
        validateTransition(match.getGameStatus(), status);
        applyStatus(match, status, !status.equals(match.getGameStatus()));
        return matchRepo.save(match);
    }

    private Match getMatchForUpdate(Long id) {
        return matchRepo.findByIdForUpdate(id)
                .orElseThrow(() -> new NoSuchElementException("Match not found"));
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
            match.setFinishedAt(LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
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
        matchRepo.delete(getMatch(id));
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
