package es.codeurjc.betsphere.dto;

import es.codeurjc.betsphere.model.ScoreRule;

public record SportSummaryDTO(Long id, String name, String iconUrl, ScoreRule scoreRule) {
}
