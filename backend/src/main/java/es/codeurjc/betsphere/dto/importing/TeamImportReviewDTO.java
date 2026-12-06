package es.codeurjc.betsphere.dto.importing;

import java.util.List;

public record TeamImportReviewDTO(String externalTeamId, String name, List<Long> candidateTeamIds) {
}
