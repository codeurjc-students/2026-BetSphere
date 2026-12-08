package es.codeurjc.betsphere.controller;

import java.security.Principal;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import es.codeurjc.betsphere.dto.importing.CalendarImportRestMapper;
import es.codeurjc.betsphere.dto.importing.MatchSyncRequestDTO;
import es.codeurjc.betsphere.dto.importing.MatchSyncResultDTO;
import es.codeurjc.betsphere.dto.importing.MatchSyncControlDTO;
import es.codeurjc.betsphere.dto.importing.MatchSyncControlRequestDTO;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.importing.MatchSyncResult;
import es.codeurjc.betsphere.service.MatchSyncService;
import es.codeurjc.betsphere.service.MatchSyncControlService;
import es.codeurjc.betsphere.service.UserService;

/** Protected by the existing admin role and CSRF rules for /api/v1/admin/**. */
@RestController
@RequestMapping("/api/v1/admin/imports/matches")
public class MatchSyncRestController {
    private final MatchSyncService synchronization;
    private final UserService users;
    private final CalendarImportRestMapper mapper;
    private final MatchSyncControlService controls;

    public MatchSyncRestController(MatchSyncService synchronization, UserService users, CalendarImportRestMapper mapper,
            MatchSyncControlService controls) {
        this.synchronization = synchronization;
        this.users = users;
        this.mapper = mapper;
        this.controls = controls;
    }

    @GetMapping("/{matchId}/sync-control")
    public ResponseEntity<MatchSyncControlDTO> getControl(@PathVariable Long matchId) {
        return ResponseEntity.ok(mapper.toDTO(controls.getControl(matchId)));
    }

    @PutMapping("/{matchId}/sync-control")
    public ResponseEntity<MatchSyncControlDTO> setControl(@PathVariable Long matchId,
            @RequestBody MatchSyncControlRequestDTO request) {
        if (request.paused() == null) throw new IllegalArgumentException("An explicit paused value is required.");
        return ResponseEntity.ok(mapper.toDTO(controls.setPaused(matchId, request.paused())));
    }

    @PostMapping("/sync")
    public ResponseEntity<List<MatchSyncResultDTO>> synchronize(@RequestBody MatchSyncRequestDTO request, Principal principal) {
        if (request.matchIds() == null) {
            throw new IllegalArgumentException("Local match IDs are required.");
        }
        User author = users.getByEmail(principal.getName());
        List<MatchSyncResult> results = synchronization.synchronizeBatch(request.matchIds(), author);
        return ResponseEntity.ok(results.stream().map(mapper::toDTO).toList());
    }
}
