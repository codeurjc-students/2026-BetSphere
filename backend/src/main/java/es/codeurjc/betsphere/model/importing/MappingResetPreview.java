package es.codeurjc.betsphere.model.importing;

import java.util.List;
import java.util.Map;
import es.codeurjc.betsphere.model.SportsDataProvider;

public record MappingResetPreview(Long competitionId, String competitionName, SportsDataProvider provider,
        String competitionCode, String confirmationToken, List<Long> importedMatchIds,
        Map<Long, String> detachableTeams) {
    public MappingResetPreview {
        importedMatchIds = List.copyOf(importedMatchIds);
        detachableTeams = Map.copyOf(detachableTeams);
    }
}
