package es.codeurjc.betsphere.controller;

import java.net.URI;
import java.security.Principal;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import es.codeurjc.betsphere.dto.importing.CalendarImportRequestDTO;
import es.codeurjc.betsphere.dto.importing.CalendarImportRestMapper;
import es.codeurjc.betsphere.dto.importing.CalendarImportResultDTO;
import es.codeurjc.betsphere.dto.importing.CompetitionMappingDTO;
import es.codeurjc.betsphere.dto.importing.CompetitionMappingRequestDTO;
import es.codeurjc.betsphere.dto.importing.TeamImportLinkDTO;
import es.codeurjc.betsphere.dto.importing.TeamImportLinkRequestDTO;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.importing.CalendarImportResult;
import es.codeurjc.betsphere.model.importing.CompetitionMappingResult;
import es.codeurjc.betsphere.service.CalendarImportService;
import es.codeurjc.betsphere.service.CompetitionImportService;
import es.codeurjc.betsphere.service.UserService;
import es.codeurjc.betsphere.service.CompetitionMappingResetService;
import es.codeurjc.betsphere.dto.importing.MappingResetPreviewDTO;
import es.codeurjc.betsphere.dto.importing.MappingResetRequestDTO;

/** Protected by the existing /api/v1/admin/** security rule, including CSRF on writes. */
@RestController
@RequestMapping("/api/v1/admin/imports/competitions")
public class CalendarImportRestController {

    private final CompetitionImportService competitions;
    private final CalendarImportService calendars;
    private final UserService users;
    private final CalendarImportRestMapper mapper;
    private final CompetitionMappingResetService resets;

    public CalendarImportRestController(CompetitionImportService competitions, CalendarImportService calendars,
            UserService users, CalendarImportRestMapper mapper, CompetitionMappingResetService resets) {
        this.competitions = competitions;
        this.calendars = calendars;
        this.users = users;
        this.mapper = mapper;
        this.resets = resets;
    }

    @GetMapping("/{competitionId}/mapping/reset-preview")
    public ResponseEntity<MappingResetPreviewDTO> previewReset(@PathVariable Long competitionId) {
        return ResponseEntity.ok(mapper.toDTO(resets.preview(competitionId)));
    }

    @DeleteMapping("/{competitionId}/mapping")
    public ResponseEntity<Void> resetMapping(@PathVariable Long competitionId, @RequestBody MappingResetRequestDTO request) {
        resets.reset(competitionId, request.confirmationToken(), request.confirmedCode(), request.detachTeamIds());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{competitionId}/mapping")
    public ResponseEntity<CompetitionMappingDTO> getMapping(@PathVariable Long competitionId) {
        return ResponseEntity.ok(mapper.toDTO(competitions.getMapping(competitionId)));
    }

    @PutMapping("/{competitionId}/mapping")
    public ResponseEntity<CompetitionMappingDTO> configureMapping(@PathVariable Long competitionId,
            @RequestBody CompetitionMappingRequestDTO request) {
        CompetitionMappingResult result = competitions.configureMapping(competitionId, request.provider(), request.competitionCode());
        CompetitionMappingDTO response = mapper.toDTO(result);
        if (result.created()) {
            URI location = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
            return ResponseEntity.created(location).body(response);
        }
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{competitionId}/calendar")
    public ResponseEntity<CalendarImportResultDTO> importCalendar(@PathVariable Long competitionId,
            @RequestBody CalendarImportRequestDTO request, Principal principal) {
        if (request.season() == null) {
            throw new IllegalArgumentException("Season is required.");
        }
        User author = users.getByEmail(principal.getName());
        CalendarImportResult result = calendars.importCalendar(competitionId, request.season(), author);
        return ResponseEntity.ok(mapper.toDTO(result));
    }

    @PutMapping("/{competitionId}/teams/{externalTeamId}")
    public ResponseEntity<TeamImportLinkDTO> linkExistingTeam(@PathVariable Long competitionId,
            @PathVariable String externalTeamId, @RequestBody TeamImportLinkRequestDTO request) {
        return ResponseEntity.ok(mapper.toDTO(competitions.linkExistingTeam(competitionId, externalTeamId, request.teamId())));
    }
}
