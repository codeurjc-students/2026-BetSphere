package es.codeurjc.betsphere.client.footballdata;

import es.codeurjc.betsphere.client.footballdata.dto.FootballDataMatchResponse;
import es.codeurjc.betsphere.client.footballdata.dto.FootballDataScoreTotalsResponse;
import es.codeurjc.betsphere.client.footballdata.dto.FootballDataTeamResponse;
import es.codeurjc.betsphere.model.importing.ExternalMatchData;
import es.codeurjc.betsphere.model.importing.ExternalMatchStatus;
import es.codeurjc.betsphere.model.importing.ExternalTeamData;

/** Provider-specific translation, kept outside the import business service. */
public class FootballDataMapper {

    public ExternalMatchData toMatchData(FootballDataMatchResponse match) {
        if (match == null || match.competition() == null || match.competition().code() == null
                || !match.competition().code().matches("[A-Z0-9]{1,100}")
                || match.season() == null || match.season().startDate() == null
                || match.season().startDate().getYear() < 1000
                || match.season().startDate().getYear() > 9999) {
            throw invalidResponse();
        }
        return toMatchData(match, match.competition().code(), match.season().startDate().getYear());
    }

    public ExternalMatchData toMatchData(FootballDataMatchResponse match, String competitionCode, int season) {
        if (match == null || match.id() == null || match.id() <= 0
                || match.season() == null || match.season().startDate() == null
                || match.season().startDate().getYear() != season) {
            throw invalidResponse();
        }
        ExternalTeamData home = toTeamData(match.homeTeam());
        ExternalTeamData away = toTeamData(match.awayTeam());
        if (home.externalId().equals(away.externalId())) {
            throw invalidResponse();
        }
        FootballDataScoreTotalsResponse score = match.score() == null ? null : match.score().fullTime();
        Integer homeScore = score == null ? null : score.home();
        Integer awayScore = score == null ? null : score.away();
        if ((homeScore != null && homeScore < 0) || (awayScore != null && awayScore < 0)) {
            throw invalidResponse();
        }
        return new ExternalMatchData(match.id(), competitionCode, season, match.utcDate(),
                toStatus(match.status()), home, away, homeScore, awayScore);
    }

    private ExternalTeamData toTeamData(FootballDataTeamResponse team) {
        if (team == null || team.id() == null || team.id() <= 0) {
            throw invalidResponse();
        }
        try {
            // Match participants do not include a reliable team country; do not infer it from the competition.
            return new ExternalTeamData(team.id().toString(), team.name(), team.shortName(), null);
        } catch (IllegalArgumentException exception) {
            throw invalidResponse();
        }
    }

    private ExternalMatchStatus toStatus(String status) {
        if (status == null) {
            throw invalidResponse();
        }
        return switch (status) {
            case "SCHEDULED", "TIMED" -> ExternalMatchStatus.SCHEDULED;
            case "IN_PLAY", "PAUSED" -> ExternalMatchStatus.PLAYING;
            case "FINISHED" -> ExternalMatchStatus.FINISHED;
            case "POSTPONED" -> ExternalMatchStatus.POSTPONED;
            case "SUSPENDED" -> ExternalMatchStatus.SUSPENDED;
            case "CANCELLED" -> ExternalMatchStatus.CANCELLED;
            case "AWARDED" -> ExternalMatchStatus.AWARDED;
            default -> throw invalidResponse();
        };
    }

    private FootballDataClientException invalidResponse() {
        return new FootballDataClientException("Football-Data returned incomplete or inconsistent match data.", null);
    }
}
