package es.codeurjc.betsphere.service;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.client.footballdata.FootballDataClient;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.importing.CalendarImportResult;
import es.codeurjc.betsphere.model.importing.ExternalMatchData;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;

@Service
public class CalendarImportService {

    private final ExternalCompetitionReferenceRepository competitionReferences;
    private final FootballDataClient client;
    private final CalendarImportWriter writer;

    public CalendarImportService(ExternalCompetitionReferenceRepository competitionReferences,
            FootballDataClient client, CalendarImportWriter writer) {
        this.competitionReferences = competitionReferences;
        this.client = client;
        this.writer = writer;
    }

    /** The controller must obtain author from the authenticated administrator, never from request JSON. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public CalendarImportResult importCalendar(Long competitionId, int season, User author) {
        if (competitionId == null || season < 1000 || season > 9999) {
            throw new IllegalArgumentException("Competition ID and a four-digit season starting year are required.");
        }
        if (author == null || author.getId() == null || author.getUsername() == null || author.getUsername().isBlank()) {
            throw new IllegalArgumentException("An identified administrator is required to import a calendar.");
        }
        ExternalCompetitionReference mapping = competitionReferences.findByCompetitionId(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition has no external mapping."));
        if (mapping.getProvider() != SportsDataProvider.FOOTBALL_DATA
                || mapping.getCompetition().getSport() == null
                || mapping.getCompetition().getSport().getScoreRule() != ScoreRule.FOOTBALL) {
            throw new IllegalArgumentException("Calendar import requires a football competition mapped to Football-Data.");
        }
        // No database transaction is held while waiting for the provider.
        List<ExternalMatchData> calendar = client.fetchCalendar(mapping.getCompetitionCode(), season);
        return writer.write(competitionId, mapping.getId(), season, calendar, author);
    }
}
