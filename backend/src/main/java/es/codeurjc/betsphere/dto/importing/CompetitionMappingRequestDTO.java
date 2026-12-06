package es.codeurjc.betsphere.dto.importing;

import es.codeurjc.betsphere.model.SportsDataProvider;

public record CompetitionMappingRequestDTO(SportsDataProvider provider, String competitionCode) {
}
