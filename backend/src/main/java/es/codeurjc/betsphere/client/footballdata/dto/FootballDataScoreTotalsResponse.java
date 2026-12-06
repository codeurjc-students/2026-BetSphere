package es.codeurjc.betsphere.client.footballdata.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record FootballDataScoreTotalsResponse(Integer home, Integer away) {
}
