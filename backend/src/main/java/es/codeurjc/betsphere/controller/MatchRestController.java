package es.codeurjc.betsphere.controller;

import static org.springframework.web.servlet.support.ServletUriComponentsBuilder.fromCurrentRequest;

import java.net.URI;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import java.security.Principal;
import java.util.Map;
import java.util.NoSuchElementException;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import es.codeurjc.betsphere.dto.MatchDTO;
import es.codeurjc.betsphere.dto.MatchMapper;
import es.codeurjc.betsphere.dto.MatchScoreUpdateDTO;
import es.codeurjc.betsphere.dto.MatchStatusDTO;
import es.codeurjc.betsphere.model.Match;
import es.codeurjc.betsphere.service.MatchService;
import es.codeurjc.betsphere.service.UserService;
import es.codeurjc.betsphere.service.MatchSyncControlService;

@RestController
@RequestMapping("/api/v1/matches")

public class MatchRestController {
    
    private final MatchService matchService;
    private final MatchMapper mapper;
    private final UserService userService;
    private final MatchSyncControlService synchronization;

    public MatchRestController(MatchService matchService, MatchMapper mapper, UserService userService,
            MatchSyncControlService synchronization){
        this.matchService = matchService;
        this.mapper = mapper;
        this.userService = userService;
        this.synchronization = synchronization;
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> invalidParameter(MethodArgumentTypeMismatchException exception) {
        String message = "date".equals(exception.getName()) ? "Invalid date. Use YYYY-MM-DD." : "Invalid request parameter.";
        return ResponseEntity.badRequest().body(Map.of("error", message));
    }

    @GetMapping({"", "/"})
    @Transactional(readOnly = true)
    public ResponseEntity<Page<MatchDTO>> getMatches(@RequestParam(name = "q", required = false) String query,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @SortDefault("id") Pageable pageable) {
        return ResponseEntity.ok(matchService.searchMatches(query, status, date, pageable).map(mapper::toDTO));
    }

    @GetMapping("/by-competition/{competitionId}")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getMatchesByCompetition(@PathVariable Long competitionId) {
        try {
            return ResponseEntity.ok(mapper.toDTOs(matchService.getMatchesByCompetition(competitionId)));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<?> getMatch(@PathVariable Long id, Authentication authentication) {
        try {
            boolean administrator = authentication != null && authentication.getAuthorities().stream()
                    .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
            Match match = matchService.getMatch(id);
            return ResponseEntity.ok(mapper.toDetailDTO(match, administrator,
                    mapper.toSynchronizationDTO(synchronization.getIfImported(id))));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping({"", "/"})
    public ResponseEntity<?> createMatch(@RequestBody MatchDTO dto, Principal principal) {
        try {
            Match match = mapper.toEntity(dto);
            match = matchService.create(match, userService.getByEmail(principal.getName()));
            URI location = fromCurrentRequest().path("/{id}").buildAndExpand(match.getId()).toUri();
            return ResponseEntity.created(location).body(mapper.toDTO(match));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(Map.of("error", e.getMessage()));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateMatch(@PathVariable Long id, @RequestBody MatchDTO dto, Principal principal) {
        try {
            return ResponseEntity.ok(mapper.toDTO(matchService.update(id, mapper.toEntity(dto), userService.getByEmail(principal.getName()))));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(Map.of("error", e.getMessage()));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteMatch(@PathVariable Long id) {
        try {
            matchService.delete(id);
            return ResponseEntity.noContent().build();
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }

    @PutMapping("/{id}/score")
    public ResponseEntity<?> updateScore(@PathVariable Long id, @RequestBody MatchScoreUpdateDTO dto, Principal principal) {
        try {
            return ResponseEntity.ok(mapper.toDTO(matchService.updateScore(id, mapper.toScore(dto.score()), dto.bestOfSets(), userService.getByEmail(principal.getName()))));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(Map.of("error", e.getMessage()));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }

    @PutMapping("/{id}/status")
    public ResponseEntity<?> updateStatus(@PathVariable Long id, @RequestBody MatchStatusDTO dto, Principal principal) {
        try {
            return ResponseEntity.ok(mapper.toDTO(matchService.updateStatus(id, dto.gameStatus(), userService.getByEmail(principal.getName()))));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(Map.of("error", e.getMessage()));
        } catch (NoSuchElementException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", e.getMessage()));
        }
    }
    
    
}
