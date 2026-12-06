package es.codeurjc.betsphere.dto.importing;

import java.util.List;
import java.util.Map;

public record MappingResetPreviewDTO(Long competitionId, String competitionName, String provider,
        String competitionCode, String confirmationToken, List<Long> importedMatchIds,
        Map<Long, String> detachableTeams) {
}
