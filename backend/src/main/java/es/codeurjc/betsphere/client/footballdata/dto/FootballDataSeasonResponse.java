package es.codeurjc.betsphere.client.footballdata.dto;

import java.time.LocalDate;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FootballDataSeasonResponse(LocalDate startDate) {
}
