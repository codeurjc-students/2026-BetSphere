package es.codeurjc.betsphere.service;

import java.util.NoSuchElementException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;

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
    private final Clock clock;
    private final Duration staleAfter;

    public MatchSyncControlService(MatchRepository matches, ExternalMatchReferenceRepository references,
            Clock clock, @Value("${betsphere.sync.stale-after:PT5M}") String staleAfter) {
        this.matches = matches;
        this.references = references;
        this.clock = clock;
        this.staleAfter = Duration.parse(staleAfter);
        if (this.staleAfter.isNegative() || this.staleAfter.isZero()) {
            throw new IllegalArgumentException("The synchronization freshness threshold must be positive.");
        }
    }

    @Transactional(readOnly = true)
    public MatchSyncControl getControl(Long matchId) {
        ExternalMatchReference reference = getReference(matchId);
        return describe(matchId, reference);
    }

    /** Public match details can also describe manually maintained matches, which have no feed. */
    @Transactional(readOnly = true)
    public MatchSyncControl getIfImported(Long matchId) {
        return references.findByMatchId(matchId).map(reference -> describe(matchId, reference)).orElse(null);
    }

    private MatchSyncControl describe(Long matchId, ExternalMatchReference reference) {
        Instant refreshedAt = reference.getLastSuccessfulSyncAt();
        String status = reference.getMatch().getGameStatus();
        boolean terminal = "FINISHED".equals(status) || "CANCELLED".equals(status);
        boolean stale = reference.isSyncPaused() || refreshedAt == null
                || (!terminal && !refreshedAt.isAfter(clock.instant().minus(staleAfter)));
        return new MatchSyncControl(matchId, reference.isSyncPaused(), refreshedAt, reference.getProvider().name(), stale);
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
        return describe(matchId, reference);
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
