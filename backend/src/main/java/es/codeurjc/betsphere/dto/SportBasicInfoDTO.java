package es.codeurjc.betsphere.dto;

import es.codeurjc.betsphere.model.ScoreRule;

public record SportBasicInfoDTO(
    String name, String iconUrl, ScoreRule scoreRule
) {
    
}
