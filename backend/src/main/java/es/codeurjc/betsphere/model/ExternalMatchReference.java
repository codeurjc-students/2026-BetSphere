package es.codeurjc.betsphere.model;

import java.util.Objects;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Keeps a fixture's provider identity stable when its local details change. */
@Entity
@Table(name = "external_match_references", uniqueConstraints = {
        @UniqueConstraint(name = "uk_external_match_provider_id", columnNames = {"provider", "external_id"})
})
public class ExternalMatchReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SportsDataProvider provider;

    @Column(name = "external_id", nullable = false)
    private Long externalId;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "match_id", nullable = false, unique = true)
    private Match match;

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean syncPaused;

    private Instant lastSuccessfulSyncAt;

    protected ExternalMatchReference() {
    }

    public ExternalMatchReference(SportsDataProvider provider, Long externalId, Match match) {
        this.provider = Objects.requireNonNull(provider, "Provider is required.");
        if (externalId == null || externalId <= 0) {
            throw new IllegalArgumentException("External match ID must be a positive number.");
        }
        this.externalId = externalId;
        this.match = Objects.requireNonNull(match, "Local match is required.");
    }

    public Long getId() { return id; }
    public SportsDataProvider getProvider() { return provider; }
    public Long getExternalId() { return externalId; }
    public Match getMatch() { return match; }
    public boolean isSyncPaused() { return syncPaused; }
    public void setSyncPaused(boolean syncPaused) { this.syncPaused = syncPaused; }
    public Instant getLastSuccessfulSyncAt() { return lastSuccessfulSyncAt; }
    public void setLastSuccessfulSyncAt(Instant lastSuccessfulSyncAt) { this.lastSuccessfulSyncAt = lastSuccessfulSyncAt; }
}
