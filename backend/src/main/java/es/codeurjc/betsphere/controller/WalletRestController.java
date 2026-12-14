package es.codeurjc.betsphere.controller;

import java.security.Principal;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import es.codeurjc.betsphere.dto.WalletCreditDTO;
import es.codeurjc.betsphere.dto.WalletMapper;
import es.codeurjc.betsphere.service.UserService;
import es.codeurjc.betsphere.service.WalletService;

@RestController
@RequestMapping("/api/v1/wallets")
public class WalletRestController {
    private final WalletService wallet;
    private final UserService users;
    private final WalletMapper mapper;
    private final boolean testCreditsEnabled;

    public WalletRestController(WalletService wallet, UserService users, WalletMapper mapper,
            @Value("${betsphere.wallet.test-credits-enabled:false}") boolean testCreditsEnabled) {
        this.wallet = wallet;
        this.mapper = mapper;
        this.users = users;
        this.testCreditsEnabled = testCreditsEnabled;
    }

    @GetMapping("/me")
    public ResponseEntity<?> balance(Principal principal) {
        return ResponseEntity.ok(mapper.toBalanceDTO(wallet.balance(users.getByEmail(principal.getName()).getId())));
    }

    @GetMapping("/me/movements")
    public ResponseEntity<?> history(Principal principal, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid wallet page or size (1-100).");
        return ResponseEntity.ok(wallet.history(users.getByEmail(principal.getName()).getId(), PageRequest.of(page, size)).map(mapper::toDTO));
    }

    @PostMapping("/{userId}/test-credits")
    public ResponseEntity<?> testCredit(@PathVariable Long userId, @RequestBody WalletCreditDTO request) {
        if (!testCreditsEnabled) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(mapper.toDTO(wallet.credit(userId, mapper.toEntity(request))));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<?> missing(NoSuchElementException error) {
        return ResponseEntity.status(404).body(Map.of("error", error.getMessage()));
    }
    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> invalid(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("error", error.getMessage()));
    }
    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<?> conflict(IllegalStateException error) {
        return ResponseEntity.status(409).body(Map.of("error", error.getMessage()));
    }
}
