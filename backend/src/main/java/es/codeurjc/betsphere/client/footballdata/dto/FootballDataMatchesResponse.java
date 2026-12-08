package es.codeurjc.betsphere.client.footballdata.dto;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Unlike a calendar, this response can contain matches from different competitions. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record FootballDataMatchesResponse(List<FootballDataMatchResponse> matches) {
}
