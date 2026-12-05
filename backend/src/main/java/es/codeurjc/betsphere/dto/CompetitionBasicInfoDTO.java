package es.codeurjc.betsphere.dto;

public record CompetitionBasicInfoDTO(
    String name, String country, Long sportId, String iconUrl, Integer defaultBestOfSets
){
    
}
