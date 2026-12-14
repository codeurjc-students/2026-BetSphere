package es.codeurjc.betsphere.service;

import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import es.codeurjc.betsphere.dto.*;
import es.codeurjc.betsphere.model.*;
import es.codeurjc.betsphere.repository.*;

@Service
public class TeamStatisticsService {
    private final TeamStatisticsRepository statistics;
    private final TeamRepository teams;
    private final CompetitionRepository competitions;
    private final MatchRepository matches;
    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    public TeamStatisticsService(TeamStatisticsRepository statistics, TeamRepository teams,
            CompetitionRepository competitions, MatchRepository matches) {
        this.statistics = statistics; this.teams = teams; this.competitions = competitions; this.matches = matches;
    }

    @Transactional(readOnly = true)
    public TeamStatisticsDTO find(Long teamId, Long competitionId, int season) {
        TeamStatistics.validateSeason(season);
        Team team = teams.findById(teamId).orElseThrow(() -> new NoSuchElementException("Team not found."));
        Competition competition = competitions.findById(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition not found."));
        Optional<TeamStatistics> saved = statistics.findByTeamIdAndCompetitionIdAndSeason(teamId, competitionId, season);
        if (saved.isEmpty() && competition.getTeams().stream().noneMatch(entry -> entry.getId().equals(teamId))) {
            throw new IllegalArgumentException("Team does not participate in this competition.");
        }
        if (competition.getSport().getScoreRule() != ScoreRule.FOOTBALL) {
            return TeamStatisticsDTO.unsupported(teamId, competitionId, season);
        }
        if (saved.isPresent()) return TeamStatisticsDTO.from(saved.get());
        return TeamStatisticsDTO.from(new TeamStatistics(team, competition, season));
    }

    @Transactional(readOnly = true)
    public List<TeamStatisticsScopeDTO> scopes(Long teamId) {
        if (!teams.existsById(teamId)) throw new NoSuchElementException("Team not found.");
        return statistics.findByTeamIdOrderByCompetitionIdAscSeasonDesc(teamId).stream()
                .map(row -> new TeamStatisticsScopeDTO(row.getCompetition().getId(), row.getCompetition().getName(), row.getSeason()))
                .toList();
    }

    /** Caller holds the match lock. Both result and summaries commit or roll back together. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void synchronize(Match match) {
        MatchStatisticsContribution previous = match.getStatisticsContribution();
        MatchStatisticsContribution current = MatchStatisticsContribution.from(match);
        if (previous != null && previous.equals(current)) return;
        boolean scoped = match.getSeason() != null && match.getHomeTeamRef() != null && match.getAwayTeamRef() != null
                && match.getCompetition() != null && match.getCompetition().getSport() != null
                && match.getCompetition().getSport().getScoreRule() == ScoreRule.FOOTBALL;
        if (Objects.equals(previous, current) && !scoped) return;
        // Sort every old/new scope before acquiring any summary row locks, including season corrections.
        TreeMap<TeamStatisticsScope, TeamStatisticsChange> deltas = new TreeMap<>();
        if (!Objects.equals(previous, current)) {
            if (previous != null) addResult(deltas, previous, -1);
            if (current != null) addResult(deltas, current, 1);
        }
        if (scoped) {
            addScope(deltas, match.getHomeTeamRef().getId(), match.getCompetition().getId(), match.getSeason());
            addScope(deltas, match.getAwayTeamRef().getId(), match.getCompetition().getId(), match.getSeason());
        }
        apply(deltas);
        match.setStatisticsContribution(current);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void remove(Match match) {
        MatchStatisticsContribution previous = match.getStatisticsContribution();
        if (previous == null) return;
        TreeMap<TeamStatisticsScope, TeamStatisticsChange> deltas = new TreeMap<>();
        addResult(deltas, previous, -1);
        apply(deltas);
        match.setStatisticsContribution(null);
    }

    private void addScope(TreeMap<TeamStatisticsScope, TeamStatisticsChange> deltas, Long teamId, Long competitionId, int season) {
        deltas.putIfAbsent(new TeamStatisticsScope(teamId, competitionId, season), TeamStatisticsChange.ZERO);
    }

    private void addResult(TreeMap<TeamStatisticsScope, TeamStatisticsChange> deltas, MatchStatisticsContribution result, int sign) {
        deltas.merge(new TeamStatisticsScope(result.homeTeamId(), result.competitionId(), result.season()),
                TeamStatisticsChange.result(result.homeGoals(), result.awayGoals(), sign), TeamStatisticsChange::plus);
        deltas.merge(new TeamStatisticsScope(result.awayTeamId(), result.competitionId(), result.season()),
                TeamStatisticsChange.result(result.awayGoals(), result.homeGoals(), sign), TeamStatisticsChange::plus);
    }

    private void apply(TreeMap<TeamStatisticsScope, TeamStatisticsChange> deltas) {
        for (Map.Entry<TeamStatisticsScope, TeamStatisticsChange> entry : deltas.entrySet()) {
            TeamStatisticsScope scope = entry.getKey();
            TeamStatisticsChange change = entry.getValue();
            statistics.ensureScope(scope.teamId(), scope.competitionId(), scope.season());
            if (!change.equals(TeamStatisticsChange.ZERO) && statistics.applyDelta(scope.teamId(), scope.competitionId(), scope.season(),
                    change.totalMatches(), change.wins(), change.draws(), change.losses(), change.goalsFor(), change.goalsAgainst()) != 1) {
                throw new IllegalStateException("Statistics do not contain the result being replaced.");
            }
            // Native atomic updates must also refresh any summary already managed in this transaction.
            statistics.findByTeamIdAndCompetitionIdAndSeason(scope.teamId(), scope.competitionId(), scope.season()).ifPresent(entityManager::refresh);
        }
    }

    @Transactional(readOnly = true)
    public List<Integer> seasons(Long competitionId) {
        requireFootballCompetition(competitionId);
        return matches.findSavedSeasons(competitionId);
    }

    private void requireFootballCompetition(Long competitionId) {
        Competition competition = competitions.findById(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition not found."));
        if (competition.getSport().getScoreRule() != ScoreRule.FOOTBALL) {
            throw new IllegalArgumentException("Statistics backfill currently supports football only.");
        }
    }

    /** Bounded keyset backfill of locally saved matches in one explicit scope. */
    @Transactional
    public StatisticsBackfillDTO backfill(Long competitionId, int season, long afterId, int limit) {
        TeamStatistics.validateSeason(season);
        if (afterId < 0 || limit < 1 || limit > 100) throw new IllegalArgumentException("Use afterId >= 0 and limit between 1 and 100.");
        requireFootballCompetition(competitionId);
        List<Long> ids = matches.findStatisticsBackfillIds(competitionId, season, afterId, PageRequest.of(0, limit));
        int processed = 0;
        for (Long id : ids) {
            Match match = matches.findByIdForUpdate(id).orElse(null);
            // Recheck the scope under the lock: it may have changed after the ID query.
            if (match != null && match.getCompetition() != null && competitionId.equals(match.getCompetition().getId())
                    && Objects.equals(match.getSeason(), season)) {
                synchronize(match);
                processed++;
            }
        }
        return new StatisticsBackfillDTO(processed, ids.isEmpty() ? afterId : ids.getLast(), ids.size() == limit);
    }
}
