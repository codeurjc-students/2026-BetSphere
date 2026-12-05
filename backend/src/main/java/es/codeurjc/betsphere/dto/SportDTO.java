package es.codeurjc.betsphere.dto;

import java.util.List;
import es.codeurjc.betsphere.model.ScoreRule;

public record SportDTO(
    Long id, String name, String iconUrl, List<CompetitionDTO> competitions, ScoreRule scoreRule
) {
    
}
