package es.codeurjc.betsphere.service;

import java.util.List;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

import org.springframework.dao.DataAccessException;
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
        if (reference.isSyncPaused()) return new MatchSyncResult(matchId, MatchSyncOutcome.PAUSED);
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

    /** One provider request for this selection, followed by one independent transaction per returned fixture. */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<MatchSyncResult> synchronizeBatch(List<Long> matchIds, User author) {
        if (author == null || author.getId() == null
                || author.getUsername() == null || author.getUsername().isBlank()) {
            throw new IllegalArgumentException("Match IDs and an identified administrator are required.");
        }
        return synchronizeSelection(matchIds, author, false);
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<MatchSyncResult> synchronizeAutomaticBatch(List<Long> matchIds) {
        return synchronizeSelection(matchIds, null, true);
    }

    private List<MatchSyncResult> synchronizeSelection(List<Long> matchIds, User author, boolean automatic) {
        if (matchIds == null || matchIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Positive local match IDs are required.");
        }
        if (matchIds.isEmpty()) return List.of();
        Map<Long, ExternalMatchReference> targets = new LinkedHashMap<>();
        for (Long matchId : matchIds) {
            if (targets.containsKey(matchId)) continue;
            ExternalMatchReference reference = references.findByMatchId(matchId)
                    .orElseThrow(() -> new NoSuchElementException("Match has no external mapping."));
            if (reference.getProvider() != SportsDataProvider.FOOTBALL_DATA) {
                throw new IllegalArgumentException("Match synchronization requires a Football-Data mapping.");
            }
            targets.put(matchId, reference);
        }
        List<Long> externalIds = targets.values().stream().filter(reference -> !reference.isSyncPaused())
                .map(ExternalMatchReference::getExternalId).toList();
        // The entire response is checked before any write, even if its order differs from the request.
        List<ExternalMatchData> response = externalIds.isEmpty() ? List.of() : client.fetchMatches(externalIds);
        Map<Long, ExternalMatchData> dataByExternalId = new HashMap<>();
        for (ExternalMatchData incoming : response) {
            if (incoming == null || !externalIds.contains(incoming.externalId())
                    || dataByExternalId.putIfAbsent(incoming.externalId(), incoming) != null) {
                throw new IllegalStateException("The feed does not match the requested fixtures.");
            }
        }
        List<MatchSyncResult> results = new ArrayList<>();
        for (Map.Entry<Long, ExternalMatchReference> target : targets.entrySet()) {
            Long matchId = target.getKey();
            ExternalMatchReference reference = target.getValue();
            if (reference.isSyncPaused()) {
                results.add(new MatchSyncResult(matchId, MatchSyncOutcome.PAUSED));
                continue;
            }
            ExternalMatchData incoming = dataByExternalId.get(reference.getExternalId());
            if (incoming == null) {
                results.add(new MatchSyncResult(matchId, MatchSyncOutcome.MISSING_FROM_FEED));
                continue;
            }
            try {
                // This call crosses the Spring proxy; a failed write rolls back before the next iteration.
                results.add(automatic ? writer.writeAutomatic(matchId, reference.getId(), incoming)
                        : writer.write(matchId, reference.getId(), incoming, author));
            } catch (IllegalArgumentException | IllegalStateException | NoSuchElementException exception) {
                results.add(new MatchSyncResult(matchId, MatchSyncOutcome.CONFLICT));
            } catch (DataAccessException exception) {
                results.add(new MatchSyncResult(matchId, MatchSyncOutcome.WRITE_FAILED));
            }
        }
        return List.copyOf(results);
    }
}
