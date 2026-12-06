package es.codeurjc.betsphere.model;

import java.util.Objects;
import java.util.Locale;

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

/** Links a provider competition to the local catalogue independently of the imported season. */
@Entity
@Table(name = "external_competition_references", uniqueConstraints = {
        @UniqueConstraint(name = "uk_external_competition_provider_code",
                columnNames = {"provider", "competition_code"})
})
public class ExternalCompetitionReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SportsDataProvider provider;

    @Column(name = "competition_code", nullable = false, length = 100)
    private String competitionCode;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "competition_id", nullable = false, unique = true)
    private Competition competition;

    protected ExternalCompetitionReference() {
    }

    public ExternalCompetitionReference(SportsDataProvider provider, String competitionCode, Competition competition) {
        this.provider = Objects.requireNonNull(provider, "Provider is required.");
        if (competitionCode == null || competitionCode.isBlank() || competitionCode.length() > 100) {
            throw new IllegalArgumentException("External competition code must contain between 1 and 100 characters.");
        }
        var normalizedCode = competitionCode.strip();
        if (!normalizedCode.chars().allMatch(character -> character >= 33 && character <= 126)) {
            throw new IllegalArgumentException("External competition code must contain printable ASCII characters without spaces.");
        }
        this.competitionCode = normalizedCode.toUpperCase(Locale.ROOT);
        this.competition = Objects.requireNonNull(competition, "Local competition is required.");
    }

    public Long getId() { return id; }
    public SportsDataProvider getProvider() { return provider; }
    public String getCompetitionCode() { return competitionCode; }
    public Competition getCompetition() { return competition; }
}
