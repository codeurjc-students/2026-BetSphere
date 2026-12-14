package es.codeurjc.betsphere.service;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.stereotype.Service;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.Sport;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.ScoreRule;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.TeamRepository;
import es.codeurjc.betsphere.repository.TeamStatisticsRepository;
import es.codeurjc.betsphere.repository.MatchRepository;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;

@Service 
public class CompetitionService {
    private final CompetitionRepository competitionRepository;
    private final SportService sportService; 
    private final TeamRepository teamRepository;
    private final MatchRepository matchRepository;
    private final ExternalCompetitionReferenceRepository externalReferences;
    private final TeamStatisticsRepository statistics;

    public CompetitionService(CompetitionRepository competitionRepository, SportService sportService,
            TeamRepository teamRepository, MatchRepository matchRepository,
            ExternalCompetitionReferenceRepository externalReferences, TeamStatisticsRepository statistics) {
        this.competitionRepository = competitionRepository;
        this.sportService = sportService;
        this.teamRepository = teamRepository;
        this.matchRepository = matchRepository;
        this.externalReferences = externalReferences;
        this.statistics = statistics;
    }

    public List<Competition> findAll() {
        return competitionRepository.findAll();
    }

    public Page<Competition> findAll(Pageable pageable) { return competitionRepository.findAll(pageable); }

    public List<Competition> findBySportId(Long sportId) {
        sportService.findById(sportId);
        return competitionRepository.findBySportId(sportId);
    }

    public Competition findById(Long id) {
        return competitionRepository.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Competition not found."));
    }

    @Transactional
    public Competition save(Competition competition) {
        return competitionRepository.save(competition);
    }

    @Transactional
    public Competition save(Competition competition, Long sportId) {
        competition.setName(validateName(competition.getName(), null));
        
        Sport sport = sportService.findById(sportId);
        competition.setSport(sport);
        validateFormat(competition);
        
        return competitionRepository.save(competition);
    }

    @Transactional
    public Competition update(Long id, Competition updatedData, Long sportId) {
        if (sportId == null) {
            throw new IllegalArgumentException("Sport ID is required.");
        }
        
        Competition existing = findById(id);
        
        existing.setName(validateName(updatedData.getName(), id));
        existing.setCountry(updatedData.getCountry());

        if (!existing.getSport().getId().equals(sportId)) {
            if (!existing.getMatches().isEmpty()) {
                throw new IllegalArgumentException("A competition with matches cannot change its sport.");
            }
            Sport newSport = sportService.findById(sportId);
            existing.setSport(newSport);
            existing.setDefaultBestOfSets(updatedData.getDefaultBestOfSets());
        }
        if (updatedData.getDefaultBestOfSets() != null) {
            if (existing.getDefaultBestOfSets() != null && !existing.getMatches().isEmpty()
                    && !updatedData.getDefaultBestOfSets().equals(existing.getDefaultBestOfSets())) {
                throw new IllegalArgumentException("The default format cannot change while the competition has matches.");
            }
            existing.setDefaultBestOfSets(updatedData.getDefaultBestOfSets());
        }
        validateFormat(existing);
        
        return competitionRepository.save(existing);
    }

    private void validateFormat(Competition competition) {
        if (competition.getSport().getScoreRule() == ScoreRule.TENNIS) {
            if (competition.getDefaultBestOfSets() == null) {
                competition.setDefaultBestOfSets(3);
            }
        } else if (competition.getDefaultBestOfSets() != null) {
            throw new IllegalArgumentException("Only a tennis competition can configure a number of sets.");
        }
    }

    @Transactional
    public void delete(Long id) {
        Competition competition = findById(id);
        if (!competition.getMatches().isEmpty()) {
            throw new IllegalStateException("Cannot delete a competition that has matches.");
        }
        if (!competition.getTeams().isEmpty()) {
            throw new IllegalStateException("Cannot delete a competition that has teams. Remove its teams first.");
        }
        externalReferences.deleteByCompetitionId(id);
        statistics.deleteByCompetitionId(id);
        competitionRepository.delete(competition);
    }

    private String validateName(String name, Long currentCompetitionId) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Competition name cannot be empty.");
        }

        String normalizedName = name.trim();
        boolean alreadyExists = currentCompetitionId == null
                ? competitionRepository.existsByNameIgnoreCase(normalizedName)
                : competitionRepository.existsByNameIgnoreCaseAndIdNot(normalizedName, currentCompetitionId);
        if (alreadyExists) {
            throw new IllegalArgumentException("A competition with this name already exists.");
        }
        return normalizedName;
    }

    @Transactional
    public Team createAndLinkTeam(Long competitionId, Team newTeam) {
        Competition competition = findForTeamUpdate(competitionId);
        
        if (newTeam.getName() == null || newTeam.getName().isBlank()) {
            throw new IllegalArgumentException("Team name cannot be empty");
        }
        if (teamRepository.findByName(newTeam.getName()).isPresent()) {
            throw new IllegalArgumentException("A team with this name already exists.");
        }
        
        Team savedTeam = teamRepository.save(newTeam);
        competition.getTeams().add(savedTeam);
        competitionRepository.save(competition);
        
        return savedTeam;
    }

    @Transactional
    public Competition linkExistingTeam(Long competitionId, Long teamId) {
        Competition competition = findForTeamUpdate(competitionId);
        Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new NoSuchElementException("Team not found."));

        if (competition.getTeams().stream().noneMatch(existing -> existing.getId().equals(teamId))) {
            competition.getTeams().add(team);
            return competitionRepository.save(competition);
        }
        throw new IllegalArgumentException("Team is already in this competition");
    }

    @Transactional
    public Competition unlinkTeam(Long competitionId, Long teamId) {
        Competition competition = findForTeamUpdate(competitionId);
        Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new NoSuchElementException("Team not found."));
        if (matchRepository.countByCompetitionAndTeam(competitionId, teamId) > 0) {
            throw new IllegalStateException("Cannot remove a team that participates in matches of this competition.");
        }
        boolean removed = competition.getTeams().removeIf(existing -> existing.getId().equals(team.getId()));
        if (!removed) {
            throw new IllegalArgumentException("Team is not in this competition");
        }
        return competitionRepository.save(competition);
    }

    private Competition findForTeamUpdate(Long competitionId) {
        return competitionRepository.findByIdForUpdate(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition not found."));
    }
}
