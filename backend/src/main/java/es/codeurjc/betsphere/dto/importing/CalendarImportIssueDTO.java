package es.codeurjc.betsphere.dto.importing;

import java.util.List;

public record CalendarImportIssueDTO(Long externalMatchId, String reason, List<TeamImportReviewDTO> teams) {
}
