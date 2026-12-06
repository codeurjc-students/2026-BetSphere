package es.codeurjc.betsphere.dto.importing;

import java.util.List;

public record CalendarImportResultDTO(Long competitionId, int season, int created, int updated, int unchanged,
        List<CalendarImportIssueDTO> pending) {
}
