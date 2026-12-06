package es.codeurjc.betsphere.service;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.ExternalTeamReference;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.importing.ExternalTeamData;
import es.codeurjc.betsphere.model.importing.TeamResolutionResult;
import es.codeurjc.betsphere.model.importing.TeamResolutionStatus;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalTeamReferenceRepository;
import es.codeurjc.betsphere.repository.TeamRepository;

@Service
public class ExternalTeamService {

    private static final Set<String> CLUB_ABBREVIATIONS = Set.of("fc", "cf", "afc", "sc", "ac", "cd");

    private final ExternalTeamReferenceRepository references;
    private final ExternalCompetitionReferenceRepository competitionReferences;
    private final TeamRepository teams;

    public ExternalTeamService(ExternalTeamReferenceRepository references,
            ExternalCompetitionReferenceRepository competitionReferences, TeamRepository teams) {
        this.references = references;
        this.competitionReferences = competitionReferences;
        this.teams = teams;
    }

    @Transactional
    public TeamResolutionResult resolve(SportsDataProvider provider, ExternalTeamData incoming, Long competitionId) {
        Objects.requireNonNull(incoming, "Provider team is required.");
        Competition competition = mappedCompetition(provider, competitionId);
        Optional<ExternalTeamReference> known = references.findByProviderAndExternalId(provider, incoming.externalId());
        if (known.isPresent()) {
            Team team = known.get().getTeam();
            associate(competition, team);
            return new TeamResolutionResult(TeamResolutionStatus.LINKED, team, List.of());
        }

        Set<String> names = Stream.of(incoming.name(), incoming.shortName())
                .filter(Objects::nonNull).map(ExternalTeamService::normalizedName)
                .filter(name -> !name.isEmpty()).collect(Collectors.toSet());
        // The pilot catalogue is small. A name match is only a review candidate, never proof of identity.
        List<Team> candidates = teams.findAll().stream()
                .filter(team -> names.contains(normalizedName(team.getName()))).toList();
        if (!candidates.isEmpty()) {
            return new TeamResolutionResult(TeamResolutionStatus.REVIEW_REQUIRED, null, candidates);
        }

        Team team = teams.save(new Team(incoming.name(), incoming.country(), null));
        references.saveAndFlush(new ExternalTeamReference(provider, incoming.externalId(), team));
        associate(competition, team);
        return new TeamResolutionResult(TeamResolutionStatus.CREATED, team, List.of());
    }

    /** Explicit administrator choice; an existing mapping cannot be silently reassigned. */
    @Transactional
    public TeamResolutionResult linkExistingTeam(SportsDataProvider provider, String externalId,
            Long teamId, Long competitionId) {
        String normalizedId = ExternalTeamReference.normalizeExternalId(externalId);
        Competition competition = mappedCompetition(provider, competitionId);
        if (teamId == null) {
            throw new IllegalArgumentException("Local team ID is required.");
        }
        Team team = teams.findById(teamId).orElseThrow(() -> new NoSuchElementException("Team not found."));
        Optional<ExternalTeamReference> known = references.findByProviderAndExternalId(provider, normalizedId);
        if (known.isPresent()) {
            if (!known.get().getTeam().getId().equals(teamId)) {
                throw new IllegalStateException("External team ID is already linked to another local team.");
            }
        } else {
            if (references.findByProviderAndTeamId(provider, teamId).isPresent()) {
                throw new IllegalStateException("Local team is already linked to another ID from this provider.");
            }
            references.saveAndFlush(new ExternalTeamReference(provider, normalizedId, team));
        }
        associate(competition, team);
        return new TeamResolutionResult(TeamResolutionStatus.LINKED, team, List.of());
    }

    private Competition mappedCompetition(SportsDataProvider provider, Long competitionId) {
        Objects.requireNonNull(provider, "Provider is required.");
        if (competitionId == null) {
            throw new IllegalArgumentException("Competition ID is required.");
        }
        ExternalCompetitionReference reference = competitionReferences.findByCompetitionId(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition has no external mapping."));
        if (reference.getProvider() != provider) {
            throw new IllegalArgumentException("Competition is mapped to a different provider.");
        }
        Competition competition = reference.getCompetition();
        if (provider == SportsDataProvider.FOOTBALL_DATA
                && (competition.getSport() == null || competition.getSport().getScoreRule() != ScoreRule.FOOTBALL)) {
            throw new IllegalArgumentException("Football-Data teams require a football competition.");
        }
        return competition;
    }

    private void associate(Competition competition, Team team) {
        if (competition.getTeams().stream().noneMatch(existing -> existing.getId().equals(team.getId()))) {
            // Competition owns the relationship and is managed within this transaction.
            competition.getTeams().add(team);
        }
    }

    private static String normalizedName(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT)
                .replace('-', ' ').replace('/', ' ')
                .replaceAll("[^\\p{L}\\p{N}\\s]", "");
        String withoutAbbreviations = Arrays.stream(normalized.strip().split("\\s+"))
                .filter(word -> !CLUB_ABBREVIATIONS.contains(word)).collect(Collectors.joining(" "));
        return withoutAbbreviations.isEmpty() ? normalized.strip() : withoutAbbreviations;
    }

}
