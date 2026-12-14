package es.codeurjc.betsphere.dto;

import java.math.BigDecimal;

public record WalletCreditDTO(BigDecimal amount, String reference) { }
