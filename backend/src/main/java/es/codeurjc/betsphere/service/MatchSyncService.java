package es.codeurjc.betsphere.service;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.client.footballdata.FootballDataClient;
import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.importing.ExternalMatchData;
import es.codeurjc.betsphere.model.importing.MatchSyncOutcome;
import es.codeurjc.betsphere.model.importing.MatchSyncResult;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;

@Service
public class MatchSyncService {
    private final ExternalMatchReferenceRepository references;
    private final FootballDataClient client;
    private final MatchSyncWriter writer;

    public MatchSyncService(ExternalMatchReferenceRepository references, FootballDataClient client, MatchSyncWriter writer) {
        this.references = references;
        this.client = client;
        this.writer = writer;
    }

    /** Manual operation: callers must supply the authenticated administrator, never a request-body author. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public MatchSyncResult synchronize(Long matchId, User author) {
        if (matchId == null || matchId <= 0 || author == null || author.getId() == null
                || author.getUsername() == null || author.getUsername().isBlank()) {
            throw new IllegalArgumentException("A match ID and an identified administrator are required.");
        }
        ExternalMatchReference reference = references.findByMatchId(matchId)
                .orElseThrow(() -> new NoSuchElementException("Match has no external mapping."));
        if (reference.getProvider() != SportsDataProvider.FOOTBALL_DATA) {
            throw new IllegalArgumentException("Match synchronization requires a Football-Data mapping.");
        }
        // Snapshot identities before HTTP; no database transaction or lock is held during the request.
        Long referenceId = reference.getId();
        Long externalId = reference.getExternalId();
        List<ExternalMatchData> response = client.fetchMatches(List.of(externalId));
        if (response.isEmpty()) return new MatchSyncResult(matchId, MatchSyncOutcome.MISSING_FROM_FEED);
        if (response.size() != 1 || !externalId.equals(response.getFirst().externalId())) {
            throw new IllegalStateException("The feed does not match the requested fixture.");
        }
        return writer.write(matchId, referenceId, response.getFirst(), author);
    }
}
