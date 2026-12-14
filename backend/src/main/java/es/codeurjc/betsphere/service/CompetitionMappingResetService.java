package es.codeurjc.betsphere.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import es.codeurjc.betsphere.model.Competition;
import es.codeurjc.betsphere.model.ExternalCompetitionReference;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.importing.MappingResetPreview;
import es.codeurjc.betsphere.repository.CompetitionRepository;
import es.codeurjc.betsphere.repository.ExternalCompetitionReferenceRepository;
import es.codeurjc.betsphere.repository.ExternalMatchReferenceRepository;
import es.codeurjc.betsphere.repository.MatchRepository;

@Service
public class CompetitionMappingResetService {
    private final ExternalCompetitionReferenceRepository mappings;
    private final ExternalMatchReferenceRepository references;
    private final CompetitionRepository competitions;
    private final MatchRepository matches;
    private final MatchService matchService;

    public CompetitionMappingResetService(ExternalCompetitionReferenceRepository mappings,
            ExternalMatchReferenceRepository references, CompetitionRepository competitions,
            MatchRepository matches, MatchService matchService) {
        this.mappings = mappings;
        this.references = references;
        this.competitions = competitions;
        this.matches = matches;
        this.matchService = matchService;
    }

    @Transactional(readOnly = true)
    public MappingResetPreview preview(Long competitionId) {
        ExternalCompetitionReference mapping = mappings.findByCompetitionId(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition has no external mapping."));
        return buildPreview(mapping, mapping.getCompetition(), matches.findByCompetitionId(competitionId));
    }

    @Transactional
    public void reset(Long competitionId, String confirmationToken, String confirmedCode, List<Long> detachTeamIds) {
        // Same first lock as the writer: a reset cannot interleave with an import's database phase.
        ExternalCompetitionReference mapping = mappings.findByCompetitionIdForUpdate(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition has no external mapping."));
        Competition competition = competitions.findByIdForUpdate(competitionId)
                .orElseThrow(() -> new NoSuchElementException("Competition not found."));
        List<Match> currentMatches = matches.findByCompetitionIdForUpdate(competitionId);
        MappingResetPreview current = buildPreview(mapping, competition, currentMatches);
        if (!Objects.equals(current.confirmationToken(), confirmationToken)) {
            throw new IllegalStateException("The competition changed. Review a new cleanup preview before confirming.");
        }
        if (!Objects.equals(mapping.getCompetitionCode(), confirmedCode)) {
            throw new IllegalArgumentException("Type the current provider code to confirm the cleanup.");
        }
        Set<Long> selectedTeams = detachTeamIds == null ? Set.of() : new HashSet<>(detachTeamIds);
        if (!current.detachableTeams().keySet().containsAll(selectedTeams)) {
            throw new IllegalStateException("A selected team is unavailable or still participates in retained matches.");
        }
        for (Long matchId : current.importedMatchIds()) {
            matchService.delete(matchId);
        }
        competition.getTeams().removeIf(team -> selectedTeams.contains(team.getId()));
        mappings.delete(mapping);
        // Surface foreign-key failures inside this transaction; every deletion rolls back together.
        matches.flush();
    }

    private MappingResetPreview buildPreview(ExternalCompetitionReference mapping, Competition competition,
            List<Match> currentMatches) {
        List<Long> importedIds = references.findMatchIdsByCompetitionIdAndProvider(competition.getId(), mapping.getProvider());
        Set<Long> imported = new HashSet<>(importedIds);
        Set<Long> protectedTeams = new HashSet<>();
        for (Match match : currentMatches) {
            if (!imported.contains(match.getId())) {
                if (match.getHomeTeamRef() != null) protectedTeams.add(match.getHomeTeamRef().getId());
                if (match.getAwayTeamRef() != null) protectedTeams.add(match.getAwayTeamRef().getId());
            }
        }
        Map<Long, String> detachable = new LinkedHashMap<>();
        competition.getTeams().stream().sorted(Comparator.comparing(Team::getId))
                .filter(team -> !protectedTeams.contains(team.getId()))
                .forEach(team -> detachable.put(team.getId(), team.getName()));
        StringBuilder snapshot = new StringBuilder();
        append(snapshot, mapping.getId(), mapping.getProvider(), mapping.getCompetitionCode(), competition.getId(), competition.getName(), importedIds);
        currentMatches.stream().sorted(Comparator.comparing(Match::getId)).forEach(match -> append(snapshot,
                match.getId(), match.getHomeTeamRef() == null ? null : match.getHomeTeamRef().getId(),
                match.getAwayTeamRef() == null ? null : match.getAwayTeamRef().getId(), match.getMatchDate(),
                match.getGameStatus(), match.getScore(), match.getSeason(), match.getHomeOdds(), match.getDrawOdds(), match.getAwayOdds(),
                match.getLastModifiedAt(), match.getLastModifiedById()));
        competition.getTeams().stream().sorted(Comparator.comparing(Team::getId))
                .forEach(team -> append(snapshot, team.getId(), team.getName()));
        return new MappingResetPreview(competition.getId(), competition.getName(), mapping.getProvider(),
                mapping.getCompetitionCode(), digest(snapshot.toString()), importedIds, detachable);
    }

    private void append(StringBuilder snapshot, Object... fields) {
        for (Object field : fields) {
            String value = String.valueOf(field);
            snapshot.append(value.length()).append(':').append(value);
        }
    }

    private String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Could not prepare cleanup confirmation.", e);
        }
    }
}
