package es.codeurjc.betsphere.controller;

import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import es.codeurjc.betsphere.service.TeamStatisticsService;
import es.codeurjc.betsphere.dto.TeamStatisticsMapper;
import org.springframework.transaction.annotation.Transactional;

@RequestMapping("/api/v1")
@RestController
public class TeamStatisticsRestController {
    private final TeamStatisticsService statistics;
    private final TeamStatisticsMapper mapper;
    public TeamStatisticsRestController(TeamStatisticsService statistics, TeamStatisticsMapper mapper) {
        this.statistics = statistics;
        this.mapper = mapper;
    }

    @GetMapping("/teams/{id}/statistics")
    @Transactional(readOnly = true)
    public ResponseEntity<?> find(@PathVariable Long id, @RequestParam Long competitionId, @RequestParam int season) {
        return ResponseEntity.ok(mapper.toDTO(statistics.find(id, competitionId, season)));
    }

    @GetMapping("/teams/{id}/statistics/scopes")
    @Transactional(readOnly = true)
    public ResponseEntity<?> scopes(@PathVariable Long id) { return ResponseEntity.ok(statistics.scopes(id).stream().map(mapper::toScopeDTO).toList()); }

    @GetMapping("/admin/statistics/seasons")
    public ResponseEntity<?> seasons(@RequestParam Long competitionId) {
        return ResponseEntity.ok(statistics.seasons(competitionId));
    }

    @PostMapping("/admin/statistics/backfill")
    public ResponseEntity<?> backfill(@RequestParam Long competitionId, @RequestParam int season,
            @RequestParam(defaultValue = "0") long afterId,
            @RequestParam(defaultValue = "100") int limit) {
        return ResponseEntity.ok(mapper.toDTO(statistics.backfill(competitionId, season, afterId, limit)));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<?> notFound(NoSuchElementException error) {
        return ResponseEntity.status(404).body(Map.of("error", error.getMessage()));
    }
    @ExceptionHandler({IllegalArgumentException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    public ResponseEntity<?> invalid(Exception error) {
        return ResponseEntity.badRequest().body(Map.of("error", error instanceof IllegalArgumentException
                ? error.getMessage() : "Invalid statistics parameter."));
    }
}
