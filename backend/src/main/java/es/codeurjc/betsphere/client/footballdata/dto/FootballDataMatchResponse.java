package es.codeurjc.betsphere.client.footballdata.dto;

import java.time.Instant;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FootballDataMatchResponse(
        Long id, Instant utcDate, String status, FootballDataSeasonResponse season,
        FootballDataCompetitionResponse competition,
        FootballDataTeamResponse homeTeam, FootballDataTeamResponse awayTeam, FootballDataScoreResponse score) {
}
