package es.codeurjc.betsphere.dto.importing;

import java.util.List;

public record MappingResetRequestDTO(String confirmationToken, String confirmedCode, List<Long> detachTeamIds) {
}
