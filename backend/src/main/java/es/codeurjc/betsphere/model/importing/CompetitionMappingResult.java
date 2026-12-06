package es.codeurjc.betsphere.model.importing;

import es.codeurjc.betsphere.model.SportsDataProvider;

public record CompetitionMappingResult(Long competitionId, SportsDataProvider provider,
        String competitionCode, boolean created) {
}
