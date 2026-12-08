package es.codeurjc.betsphere.service;

import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.ExternalMatchReference;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.model.importing.MatchSyncControl;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;

@Service
public class MatchSyncControlService {
    private final MatchRepository matches;
    private final ExternalMatchReferenceRepository references;

    public MatchSyncControlService(MatchRepository matches, ExternalMatchReferenceRepository references) {
        this.matches = matches;
        this.references = references;
    }

    @Transactional(readOnly = true)
    public MatchSyncControl getControl(Long matchId) {
        ExternalMatchReference reference = getReference(matchId);
        return new MatchSyncControl(matchId, reference.isSyncPaused(), reference.getLastSuccessfulSyncAt());
    }

    @Transactional
    public MatchSyncControl setPaused(Long matchId, boolean paused) {
        if (matchId == null || matchId <= 0) throw new IllegalArgumentException("A positive match ID is required.");
        // The writer uses the same match lock, so pause and provider writes are serialized.
        matches.findByIdForUpdate(matchId).orElseThrow(() -> new NoSuchElementException("Match not found."));
        ExternalMatchReference reference = getReference(matchId);
        if (reference.isSyncPaused() != paused) {
            reference.setSyncPaused(paused);
            references.save(reference);
        }
        // Resuming only enables future synchronization; it does not fetch or modify the score.
        return new MatchSyncControl(matchId, reference.isSyncPaused(), reference.getLastSuccessfulSyncAt());
    }

    private ExternalMatchReference getReference(Long matchId) {
        if (matchId == null || matchId <= 0) throw new IllegalArgumentException("A positive match ID is required.");
        ExternalMatchReference reference = references.findByMatchId(matchId)
                .orElseThrow(() -> new NoSuchElementException("Match has no external mapping."));
        if (reference.getProvider() != SportsDataProvider.FOOTBALL_DATA) {
            throw new IllegalArgumentException("Synchronization control requires a Football-Data mapping.");
        }
        return reference;
    }
}
