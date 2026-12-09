package es.codeurjc.betsphere.client.footballdata;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import es.codeurjc.betsphere.client.footballdata.dto.FootballDataCalendarResponse;
import es.codeurjc.betsphere.client.footballdata.dto.FootballDataMatchResponse;
import es.codeurjc.betsphere.client.footballdata.dto.FootballDataMatchesResponse;
import es.codeurjc.betsphere.model.importing.ExternalMatchData;

public class FootballDataClient {

    private final RestClient restClient;
    private final String apiToken;
    private final FootballDataMapper mapper;
    private final FootballDataRequestBudget budget;

    public FootballDataClient(RestClient restClient, String apiToken, FootballDataMapper mapper) {
        this(restClient, apiToken, mapper, new FootballDataRequestBudget(java.time.Clock.systemUTC(), 8, java.time.Duration.ofMinutes(5)));
    }

    public FootballDataClient(RestClient restClient, String apiToken, FootballDataMapper mapper, FootballDataRequestBudget budget) {
        this.restClient = restClient;
        this.apiToken = apiToken;
        this.mapper = mapper;
        this.budget = budget;
    }

    public List<ExternalMatchData> fetchCalendar(String competitionCode, int season) {
        String code = competitionCode == null ? "" : competitionCode.strip().toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9]{1,100}") || season < 1000 || season > 9999) {
            throw new IllegalArgumentException("A competition code and a four-digit season starting year are required.");
        }
        FootballDataCalendarResponse response = fetch("/competitions/" + code + "/matches?season=" + season,
                FootballDataCalendarResponse.class, "calendar");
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

    /** Missing IDs remain missing: an empty or partial feed does not imply a match result. */
    public List<ExternalMatchData> fetchMatches(List<Long> externalIds) {
        if (externalIds == null || externalIds.stream().anyMatch(id -> id == null || id <= 0)) {
            throw new IllegalArgumentException("Positive external match IDs are required.");
        }
        if (externalIds.isEmpty()) return List.of();
        String ids = externalIds.stream().distinct().map(String::valueOf).collect(Collectors.joining(","));
        Set<Long> requested = new HashSet<>(externalIds);
        FootballDataMatchesResponse response = fetch("/matches?ids=" + ids,
                FootballDataMatchesResponse.class, "matches");
        if (response == null || response.matches() == null) {
            throw new FootballDataClientException("Football-Data returned an incomplete match list.", null);
        }
        List<ExternalMatchData> matches = new ArrayList<>();
        Set<Long> returned = new HashSet<>();
        for (FootballDataMatchResponse match : response.matches()) {
            ExternalMatchData data = mapper.toMatchData(match);
            if (!requested.contains(data.externalId()) || !returned.add(data.externalId())) {
                throw new FootballDataClientException("Football-Data returned unexpected or duplicate fixture identifiers.", null);
            }
            matches.add(data);
        }
        return List.copyOf(matches);
    }

    private <T> T fetch(String uri, Class<T> responseType, String resource) {
        if (apiToken == null || apiToken.isBlank()) {
            throw new FootballDataClientException("Football-Data API token is not configured.", null);
        }
        budget.acquire();
        try {
            return restClient.get()
                    .uri(uri)
                    .header("X-Auth-Token", apiToken)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve().body(responseType);
        } catch (RestClientResponseException exception) {
            int status = exception.getStatusCode().value();
            if (status == 429) budget.deferAfterQuotaResponse();
            String message = switch (status) {
                case 401 -> "Football-Data rejected the API credentials.";
                case 403 -> "The competition or season is not available with the configured Football-Data subscription.";
                case 404 -> "Football-Data could not find the requested " + resource + ".";
                case 429 -> "Football-Data request limit reached. Try again later.";
                default -> "Football-Data could not provide the requested " + resource + ".";
            };
            throw new FootballDataClientException(message, status);
        } catch (ResourceAccessException exception) {
            throw new FootballDataClientException("Football-Data could not be reached within the configured time limits.", null);
        } catch (RestClientException exception) {
            throw new FootballDataClientException("Football-Data returned an unreadable " + resource + ".", null);
        }
    }
}
