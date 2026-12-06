package es.codeurjc.betsphere.service;

import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.model.SportsDataProvider;
import es.codeurjc.betsphere.model.importing.CompetitionMappingResult;
import es.codeurjc.betsphere.model.importing.TeamResolutionResult;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;

@Service
public class CompetitionImportService {

    private final CompetitionRepository competitions;
    private final ExternalCompetitionReferenceRepository mappings;
    private final ExternalTeamService teams;

    public CompetitionImportService(CompetitionRepository competitions,
            ExternalCompetitionReferenceRepository mappings, ExternalTeamService teams) {
        this.competitions = competitions;
        this.mappings = mappings;
        this.teams = teams;
    }

    @Transactional(readOnly = true)
    public CompetitionMappingResult getMapping(Long competitionId) {
        ExternalCompetitionReference mapping = mappings.findByCompetitionId(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition has no external mapping."));
        return new CompetitionMappingResult(competitionId, mapping.getProvider(), mapping.getCompetitionCode(), false);
    }

    @Transactional
    public CompetitionMappingResult configureMapping(Long competitionId, SportsDataProvider provider, String competitionCode) {
        String code = competitionCode == null ? "" : competitionCode.strip().toUpperCase(Locale.ROOT);
        if (competitionId == null || competitionId <= 0 || provider == null || !code.matches("[A-Z0-9]{1,100}")) {
            throw new IllegalArgumentException("Competition ID, provider and a valid competition code are required.");
        }
        Competition competition = competitions.findByIdForUpdate(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition not found."));
        if (provider != SportsDataProvider.FOOTBALL_DATA || competition.getSport() == null
                || competition.getSport().getScoreRule() != ScoreRule.FOOTBALL) {
            throw new IllegalArgumentException("Football-Data mapping requires a football competition.");
        }
        Optional<ExternalCompetitionReference> existing = mappings.findByCompetitionId(competitionId);
        if (existing.isPresent()) {
            if (existing.get().getProvider() != provider || !existing.get().getCompetitionCode().equals(code)) {
                throw new IllegalStateException("Competition is already mapped. An existing mapping cannot be reassigned.");
            }
            return new CompetitionMappingResult(competitionId, provider, code, false);
        }
        if (mappings.findByProviderAndCompetitionCode(provider, code).isPresent()) {
            throw new IllegalStateException("Provider competition is already mapped to another local competition.");
        }
        mappings.saveAndFlush(new ExternalCompetitionReference(provider, code, competition));
        return new CompetitionMappingResult(competitionId, provider, code, true);
    }

    @Transactional
    public TeamResolutionResult linkExistingTeam(Long competitionId, String externalTeamId, Long teamId) {
        ExternalCompetitionReference mapping = mappings.findByCompetitionIdForUpdate(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition has no external mapping."));
        return teams.linkExistingTeam(mapping.getProvider(), externalTeamId, teamId, competitionId);
    }
}
