package es.codeurjc.betsphere.dto;

import java.math.BigDecimal;
import java.time.Instant;
import es.codeurjc.betsphere.model.WalletMovement;

public record WalletMovementDTO(Long id, WalletMovement.Type type, BigDecimal amount,
        String reference, Instant createdAt, Long reversedMovementId) { }
