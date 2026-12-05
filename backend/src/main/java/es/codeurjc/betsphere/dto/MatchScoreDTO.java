package es.codeurjc.betsphere.dto;

import java.util.List;

public record MatchScoreDTO(Integer homeTotal, Integer awayTotal, List<SetScoreDTO> sets) {
    public record SetScoreDTO(int homeGames, int awayGames, boolean completed) {}
}
