package es.codeurjc.betsphere.model;

import java.util.Objects;
import jakarta.persistence.*;

/** Saved football results for exactly one team, competition and season starting year. */
@Entity
@Table(name = "team_statistics", uniqueConstraints = @UniqueConstraint(
        name = "uk_team_statistics_scope", columnNames = {"team_id", "competition_id", "season"}))
public class TeamStatistics {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "competition_id", nullable = false)
    private Competition competition;
    @Column(nullable = false)
    private int season;
    private long totalMatches;
    private long wins;
    private long draws;
    private long losses;
    private long goalsFor;
    private long goalsAgainst;

    protected TeamStatistics() { }

    public TeamStatistics(Team team, Competition competition, int season) {
        validateSeason(season);
        this.team = Objects.requireNonNull(team);
        this.competition = Objects.requireNonNull(competition);
        if (competition.getSport() == null || competition.getSport().getScoreRule() != ScoreRule.FOOTBALL) {
            throw new IllegalArgumentException("Football statistics require a football competition.");
        }
        this.season = season;
    }

    public static void validateSeason(int season) {
        if (season < 1000 || season > 9999) throw new IllegalArgumentException("Season must be a four-digit starting year.");
    }

    public Long getId() { return id; }
    public Team getTeam() { return team; }
    public Competition getCompetition() { return competition; }
    public int getSeason() { return season; }
    public long getTotalMatches() { return totalMatches; }
    public long getWins() { return wins; }
    public long getDraws() { return draws; }
    public long getLosses() { return losses; }
    public long getGoalsFor() { return goalsFor; }
    public long getGoalsAgainst() { return goalsAgainst; }
    public long getGoalDifference() { return goalsFor - goalsAgainst; }
}
