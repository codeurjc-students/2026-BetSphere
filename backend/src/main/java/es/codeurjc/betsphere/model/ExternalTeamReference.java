package es.codeurjc.betsphere.model;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** Links provider identity to a local team without changing its curated data. */
@Entity
@Table(name = "external_team_references", uniqueConstraints = {
        @UniqueConstraint(name = "uk_external_team_provider_id", columnNames = {"provider", "external_id"}),
        @UniqueConstraint(name = "uk_external_team_provider_team", columnNames = {"provider", "team_id"})
})
public class ExternalTeamReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SportsDataProvider provider;

    // ASCII keeps the complete 1000-character identity within MySQL's index size limit.
    @Column(name = "external_id", nullable = false, length = 1000,
            columnDefinition = "varchar(1000) character set ascii collate ascii_bin")
    private String externalId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    protected ExternalTeamReference() {
    }

    public ExternalTeamReference(SportsDataProvider provider, String externalId, Team team) {
        this.provider = Objects.requireNonNull(provider, "Provider is required.");
        this.externalId = normalizeExternalId(externalId);
        this.team = Objects.requireNonNull(team, "Local team is required.");
    }

    public static String normalizeExternalId(String externalId) {
        if (externalId == null || externalId.isBlank() || externalId.length() > 1000) {
            throw new IllegalArgumentException("External team ID must contain between 1 and 1000 characters.");
        }
        var normalized = externalId.strip();
        if (!normalized.chars().allMatch(character -> character >= 33 && character <= 126)) {
            throw new IllegalArgumentException("External team ID must contain printable ASCII characters without spaces.");
        }
        return normalized;
    }

    public Long getId() { return id; }
    public SportsDataProvider getProvider() { return provider; }
    public String getExternalId() { return externalId; }
    public Team getTeam() { return team; }
}
