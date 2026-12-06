package es.codeurjc.betsphere.client.footballdata.dto;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FootballDataCalendarResponse(
        FootballDataCompetitionResponse competition, List<FootballDataMatchResponse> matches) {
}
