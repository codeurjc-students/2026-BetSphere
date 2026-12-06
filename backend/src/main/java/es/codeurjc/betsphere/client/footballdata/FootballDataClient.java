package es.codeurjc.betsphere.client.footballdata;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import es.codeurjc.betsphere.client.footballdata.dto.FootballDataCalendarResponse;
import es.codeurjc.betsphere.client.footballdata.dto.FootballDataMatchResponse;
import es.codeurjc.betsphere.model.importing.ExternalMatchData;

public class FootballDataClient {

    private final RestClient restClient;
    private final String apiToken;
    private final FootballDataMapper mapper;

    public FootballDataClient(RestClient restClient, String apiToken, FootballDataMapper mapper) {
        this.restClient = restClient;
        this.apiToken = apiToken;
        this.mapper = mapper;
    }

    public List<ExternalMatchData> fetchCalendar(String competitionCode, int season) {
        String code = competitionCode == null ? "" : competitionCode.strip().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9]{1,100}") || season < 1000 || season > 9999) {
            throw new IllegalArgumentException("A competition code and a four-digit season starting year are required.");
        }
        if (apiToken == null || apiToken.isBlank()) {
            throw new FootballDataClientException("Football-Data API token is not configured.", null);
        }
        FootballDataCalendarResponse response;
        try {
            response = restClient.get()
                    .uri("/competitions/{code}/matches?season={season}", code, season)
                    .header("X-Auth-Token", apiToken)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve().body(FootballDataCalendarResponse.class);
        } catch (RestClientResponseException exception) {
            int status = exception.getStatusCode().value();
            String message = switch (status) {
                case 401 -> "Football-Data rejected the API credentials.";
                case 403 -> "The competition or season is not available with the configured Football-Data subscription.";
                case 404 -> "Football-Data could not find the requested calendar.";
                case 429 -> "Football-Data request limit reached. Try again later.";
                default -> "Football-Data could not provide the requested calendar.";
            };
            throw new FootballDataClientException(message, status);
        } catch (ResourceAccessException exception) {
            throw new FootballDataClientException("Football-Data could not be reached within the configured time limits.", null);
        } catch (RestClientException exception) {
            throw new FootballDataClientException("Football-Data returned an unreadable calendar.", null);
        }
        if (response == null || response.competition() == null
                || !code.equals(response.competition().code()) || response.matches() == null) {
            throw new FootballDataClientException("Football-Data returned an incomplete or inconsistent calendar.", null);
        }
        List<ExternalMatchData> matches = new ArrayList<>();
        Set<Long> identifiers = new HashSet<>();
        for (FootballDataMatchResponse match : response.matches()) {
            ExternalMatchData data = mapper.toMatchData(match, code, season);
            if (!identifiers.add(data.externalId())) {
                throw new FootballDataClientException("Football-Data returned duplicate fixture identifiers.", null);
            }
            matches.add(data);
        }
        return List.copyOf(matches);
    }
}
