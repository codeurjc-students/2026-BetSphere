package es.codeurjc.betsphere.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import es.codeurjc.betsphere.model.TeamStatistics;

public interface TeamStatisticsRepository extends JpaRepository<TeamStatistics, Long> {
    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query(value = """
        insert into team_statistics (team_id, competition_id, season, total_matches, wins, draws, losses, goals_for, goals_against)
        values (:teamId, :competitionId, :season, 0, 0, 0, 0, 0, 0)
        on duplicate key update id = id
        """, nativeQuery = true)
    void ensureScope(Long teamId, Long competitionId, int season);

    @org.springframework.data.jpa.repository.Modifying(flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query(value = """
        update team_statistics set total_matches = total_matches + :played, wins = wins + :wins,
          draws = draws + :draws, losses = losses + :losses,
          goals_for = goals_for + :scored, goals_against = goals_against + :conceded
        where team_id = :teamId and competition_id = :competitionId and season = :season
          and total_matches + :played >= 0 and wins + :wins >= 0
          and draws + :draws >= 0 and losses + :losses >= 0
          and goals_for + :scored >= 0 and goals_against + :conceded >= 0
        """, nativeQuery = true)
    int applyDelta(Long teamId, Long competitionId, int season, long played, long wins, long draws,
            long losses, long scored, long conceded);
    Optional<TeamStatistics> findByTeamIdAndCompetitionIdAndSeason(Long teamId, Long competitionId, int season);
    @EntityGraph(attributePaths = {"competition", "competition.sport"})
    List<TeamStatistics> findByTeamIdOrderByCompetitionIdAscSeasonDesc(Long teamId);
    void deleteByTeamId(Long teamId);
    void deleteByCompetitionId(Long competitionId);
}
