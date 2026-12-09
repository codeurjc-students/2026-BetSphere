package es.codeurjc.betsphere.controller;

import java.util.Map;
import java.util.NoSuchElementException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import es.codeurjc.betsphere.client.footballdata.FootballDataClientException;

/** Error-to-HTTP translation scoped to import operations. */
@RestControllerAdvice(assignableTypes = {CalendarImportRestController.class, MatchSyncRestController.class})
public class ImportExceptionHandler {

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Map<String, String>> notFound(NoSuchElementException exception) {
        return ResponseEntity.status(404).body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalidRequest(IllegalArgumentException exception) {
        return ResponseEntity.status(422).body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, String>> conflict(IllegalStateException exception) {
        return ResponseEntity.status(409).body(Map.of("error", exception.getMessage()));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> conflictingWrite() {
        return ResponseEntity.status(409).body(Map.of("error", "An import reference conflicts with existing data. Refresh and retry."));
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    public ResponseEntity<Map<String, String>> concurrentWrite() {
        return ResponseEntity.status(409).body(Map.of("error", "The competition is being modified. Refresh the cleanup preview and retry."));
    }

    @ExceptionHandler(FootballDataClientException.class)
    public ResponseEntity<Map<String, String>> providerFailure(FootballDataClientException exception) {
        Integer upstream = exception.getHttpStatus();
        int status = upstream == null || upstream == 429 ? 503
                : upstream == 403 || upstream == 404 ? 422 : 502;
        return ResponseEntity.status(status).body(Map.of("error", exception.getMessage()));
    }
}
