package es.codeurjc.betsphere.unit.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.env.MapPropertySource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import es.codeurjc.betsphere.client.footballdata.FootballDataClient;
import es.codeurjc.betsphere.client.footballdata.FootballDataClientException;
import es.codeurjc.betsphere.client.footballdata.FootballDataMapper;
import es.codeurjc.betsphere.config.FootballDataConfig;
import es.codeurjc.betsphere.model.importing.ExternalMatchData;
import es.codeurjc.betsphere.model.importing.ExternalMatchStatus;

class FootballDataClientTest {

    private MockRestServiceServer server;
    private FootballDataClient client;
    private String calendar;

    @BeforeEach
    void setUp() throws IOException {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.football-data.org/v4");
        server = MockRestServiceServer.bindTo(builder).build();
        client = new FootballDataClient(builder.build(), "test-secret-token", new FootballDataMapper());
        calendar = new ClassPathResource("football-data/calendar.json").getContentAsString(StandardCharsets.UTF_8);
    }

    @Test
    void sendsTheSelectedSeasonAndPrivateHeaderAndReturnsProviderIndependentData() {
        server.expect(requestTo("https://api.football-data.org/v4/competitions/PD/matches?season=2026"))
                .andExpect(method(HttpMethod.GET)).andExpect(header("X-Auth-Token", "test-secret-token"))
                .andRespond(withSuccess(calendar, MediaType.APPLICATION_JSON));

        List<ExternalMatchData> matches = client.fetchCalendar(" pd ", 2026);

        assertThat(matches).hasSize(1);
        ExternalMatchData match = matches.getFirst();
        assertThat(match.externalId()).isEqualTo(564770L);
        assertThat(match.competitionCode()).isEqualTo("PD");
        assertThat(match.season()).isEqualTo(2026);
        assertThat(match.kickoff()).isEqualTo(Instant.parse("2026-12-04T20:00:00Z"));
        assertThat(match.status()).isEqualTo(ExternalMatchStatus.SCHEDULED);
        assertThat(match.homeTeam().externalId()).isEqualTo("263");
        assertThat(match.homeTeam().name()).isEqualTo("Deportivo Alaves");
        assertThat(match.awayTeam().shortName()).isEqualTo("Espanyol");
        assertThat(match.homeTeam().country()).isNull();
        assertThat(match.homeScore()).isNull();
        assertThat(match.awayScore()).isNull();
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({"SCHEDULED,SCHEDULED", "TIMED,SCHEDULED", "IN_PLAY,PLAYING", "PAUSED,PLAYING",
            "FINISHED,FINISHED", "POSTPONED,POSTPONED", "SUSPENDED,SUSPENDED", "CANCELLED,CANCELLED", "AWARDED,AWARDED"})
    void translatesStatusesWithoutTreatingSuspendedOrAwardedMatchesAsFinished(String source, ExternalMatchStatus expected) {
        server.expect(requestTo(calendarUrl())).andRespond(
                withSuccess(calendar.replace("\"TIMED\"", "\"" + source + "\""), MediaType.APPLICATION_JSON));

        assertThat(client.fetchCalendar("PD", 2026).getFirst().status()).isEqualTo(expected);
        server.verify();
    }

    @Test
    void readsFinalScoresWithoutReplacingUnknownValuesWithZero() {
        String finished = calendar.replace("\"TIMED\"", "\"FINISHED\"")
                .replace("\"home\": null, \"away\": null", "\"home\": 2, \"away\": 1");
        server.expect(requestTo(calendarUrl())).andRespond(withSuccess(finished, MediaType.APPLICATION_JSON));

        ExternalMatchData match = client.fetchCalendar("PD", 2026).getFirst();

        assertThat(match.homeScore()).isEqualTo(2);
        assertThat(match.awayScore()).isEqualTo(1);
        server.verify();
    }

    @Test
    void acceptsAnEmptyCalendarAsAValidResponse() {
        server.expect(requestTo(calendarUrl())).andRespond(withSuccess(
                "{\"competition\":{\"code\":\"PD\"},\"matches\":[]}", MediaType.APPLICATION_JSON));

        assertThat(client.fetchCalendar("PD", 2026)).isEmpty();
        server.verify();
    }

    @Test
    void retainsUnknownKickoffDatesWithoutInventingATime() {
        server.expect(requestTo(calendarUrl())).andRespond(withSuccess(
                calendar.replace("\"2026-12-04T20:00:00Z\"", "null"), MediaType.APPLICATION_JSON));

        assertThat(client.fetchCalendar("PD", 2026).getFirst().kickoff()).isNull();
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 404, 429, 500})
    void reportsHttpFailuresWithoutExposingTheProviderBodyOrRetrying(int status) {
        server.expect(requestTo(calendarUrl())).andRespond(withStatus(HttpStatusCode.valueOf(status))
                .contentType(MediaType.APPLICATION_JSON).body("{\"message\":\"test-secret-token\"}"));

        assertThatThrownBy(() -> client.fetchCalendar("PD", 2026))
                .isInstanceOfSatisfying(FootballDataClientException.class, exception -> {
                    assertThat(exception.getHttpStatus()).isEqualTo(status);
                    assertThat(exception.getMessage()).doesNotContain("test-secret-token");
                    assertThat(exception.getCause()).isNull();
                });
        server.verify();
    }

    @Test
    void reportsNetworkTimeoutWithoutExposingTransportDetails() {
        server.expect(requestTo(calendarUrl())).andRespond(withException(new SocketTimeoutException("test-secret-token")));

        assertThatThrownBy(() -> client.fetchCalendar("PD", 2026))
                .isInstanceOf(FootballDataClientException.class)
                .hasMessage("Football-Data could not be reached within the configured time limits.")
                .hasNoCause();
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "null", "not-json", "{\"competition\":{\"code\":\"PL\"},\"matches\":[]}"})
    void rejectsUnreadableOrInconsistentCalendarEnvelopes(String body) {
        server.expect(requestTo(calendarUrl())).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.fetchCalendar("PD", 2026)).isInstanceOf(FootballDataClientException.class);
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"wrong-season", "missing-team", "unknown-status", "negative-score", "same-teams"})
    void rejectsInvalidFixturesInsteadOfReturningAPartialCalendar(String fault) {
        String body = switch (fault) {
            case "wrong-season" -> calendar.replace("2026-08-15", "2025-08-15");
            case "missing-team" -> calendar.replace("\"id\": 263", "\"id\": null");
            case "unknown-status" -> calendar.replace("\"TIMED\"", "\"NEW_STATUS\"");
            case "negative-score" -> calendar.replace("\"home\": null", "\"home\": -1");
            case "same-teams" -> calendar.replace("\"id\": 80", "\"id\": 263");
            default -> throw new IllegalArgumentException(fault);
        };
        server.expect(requestTo(calendarUrl())).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.fetchCalendar("PD", 2026)).isInstanceOf(FootballDataClientException.class);
        server.verify();
    }

    @Test
    void rejectsRepeatedFixtureIdsWithinTheSameResponse() {
        String fixture = calendar.substring(calendar.indexOf("    {", calendar.indexOf("\"matches\"")),
                calendar.lastIndexOf("\n  ]"));
        String duplicated = calendar.replace("\n  ]", ",\n" + fixture + "\n  ]");
        server.expect(requestTo(calendarUrl())).andRespond(withSuccess(duplicated, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.fetchCalendar("PD", 2026))
                .isInstanceOf(FootballDataClientException.class)
                .hasMessage("Football-Data returned duplicate fixture identifiers.");
        server.verify();
    }

    @Test
    void rejectsUnsafeCodesAndInvalidSeasonsBeforeMakingAnyRequest() {
        assertThatThrownBy(() -> client.fetchCalendar("PD/../../users", 2026)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.fetchCalendar(null, 2026)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.fetchCalendar("PD", 26)).isInstanceOf(IllegalArgumentException.class);
        server.verify();
    }

    @Test
    void applicationConfigurationCanStartWithoutATokenButImportRequiresIt() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(
                    new MapPropertySource("test-football-data", Map.of("football-data.api-token", "")));
            context.register(FootballDataConfig.class);
            context.refresh();
            FootballDataClient unconfigured = context.getBean(FootballDataClient.class);
            assertThatThrownBy(() -> unconfigured.fetchCalendar("PD", 2026))
                    .isInstanceOf(FootballDataClientException.class)
                    .hasMessage("Football-Data API token is not configured.");
        }
    }

    private String calendarUrl() {
        return "https://api.football-data.org/v4/competitions/PD/matches?season=2026";
    }

    @Test
    void fetchesDistinctIdsInOneRequestAndReadsEachMatchesCompetitionAndSeason() {
        String first = matchFixture();
        String second = first.replace("564770", "564771").replace("\"PD\"", "\"PL\"")
                .replace("2026-08-15", "2025-08-15");
        server.expect(requestTo("https://api.football-data.org/v4/matches?ids=564770,564771"))
                .andExpect(method(HttpMethod.GET)).andExpect(header("X-Auth-Token", "test-secret-token"))
                .andRespond(withSuccess("{\"matches\":[" + second + "," + first + "]}", MediaType.APPLICATION_JSON));

        List<ExternalMatchData> matches = client.fetchMatches(List.of(564770L, 564771L, 564770L));

        assertThat(matches).extracting(ExternalMatchData::externalId).containsExactly(564771L, 564770L);
        assertThat(matches.getFirst().competitionCode()).isEqualTo("PL");
        assertThat(matches.getFirst().season()).isEqualTo(2025);
        assertThat(matches.getLast().competitionCode()).isEqualTo("PD");
        server.verify();
    }

    @ParameterizedTest
    @CsvSource({"TIMED,SCHEDULED", "IN_PLAY,PLAYING", "PAUSED,PLAYING", "FINISHED,FINISHED",
            "SUSPENDED,SUSPENDED", "AWARDED,AWARDED"})
    void translatesPolledStatesAndScores(String status, ExternalMatchStatus expected) {
        String fixture = matchFixture().replace("\"TIMED\"", "\"" + status + "\"")
                .replace("\"home\": null, \"away\": null", "\"home\": 2, \"away\": 1");
        expectMatches("{\"matches\":[" + fixture + "]}");

        ExternalMatchData match = client.fetchMatches(List.of(564770L)).getFirst();

        assertThat(match.status()).isEqualTo(expected);
        assertThat(match.homeScore()).isEqualTo(2);
        assertThat(match.awayScore()).isEqualTo(1);
        server.verify();
    }

    @Test
    void preservesUnknownScoresAndDoesNotInventMissingMatches() {
        server.expect(requestTo("https://api.football-data.org/v4/matches?ids=564770,564771"))
                .andRespond(withSuccess("{\"matches\":[" + matchFixture() + "]}", MediaType.APPLICATION_JSON));

        List<ExternalMatchData> matches = client.fetchMatches(List.of(564770L, 564771L));

        assertThat(matches).hasSize(1);
        assertThat(matches.getFirst().homeScore()).isNull();
        assertThat(matches.getFirst().awayScore()).isNull();
        server.verify();
    }

    @Test
    void acceptsAnEmptyFeedWithoutInventingAResult() {
        expectMatches("{\"matches\":[]}");
        assertThat(client.fetchMatches(List.of(564770L))).isEmpty();
        server.verify();
    }

    @Test
    void skipsEmptySelectionsAndRejectsInvalidIdsBeforeSendingARequest() {
        assertThat(client.fetchMatches(List.of())).isEmpty();
        assertThatThrownBy(() -> client.fetchMatches(null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.fetchMatches(List.of(0L))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.fetchMatches(List.of(-1L))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> client.fetchMatches(java.util.Arrays.asList(564770L, null)))
                .isInstanceOf(IllegalArgumentException.class);
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "null", "not-json", "{\"matches\":null}"})
    void rejectsUnreadableMatchLists(String body) {
        expectMatches(body);
        assertThatThrownBy(() -> client.fetchMatches(List.of(564770L))).isInstanceOf(FootballDataClientException.class);
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(strings = {"unexpected-id", "duplicate-id", "missing-competition", "missing-season", "unknown-status", "negative-score"})
    void rejectsInconsistentPolledMatchesWithoutReturningPartialData(String fault) {
        String fixture = matchFixture();
        String body = switch (fault) {
            case "unexpected-id" -> fixture.replace("564770", "999999");
            case "duplicate-id" -> fixture + "," + fixture;
            case "missing-competition" -> fixture.replace("\"competition\":{\"code\":\"PD\"}", "\"competition\":null");
            case "missing-season" -> fixture.replace("2026-08-15", "invalid-date");
            case "unknown-status" -> fixture.replace("TIMED", "NEW_STATUS");
            case "negative-score" -> fixture.replace("\"home\": null", "\"home\": -1");
            default -> throw new IllegalArgumentException(fault);
        };
        expectMatches("{\"matches\":[" + body + "]}");
        assertThatThrownBy(() -> client.fetchMatches(List.of(564770L))).isInstanceOf(FootballDataClientException.class);
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {401, 403, 404, 429, 500})
    void reportsPollingFailuresWithoutLeakingDetailsOrRetrying(int status) {
        server.expect(requestTo("https://api.football-data.org/v4/matches?ids=564770"))
                .andRespond(withStatus(HttpStatusCode.valueOf(status)).body("test-secret-token"));
        assertThatThrownBy(() -> client.fetchMatches(List.of(564770L)))
                .isInstanceOfSatisfying(FootballDataClientException.class, exception -> {
                    assertThat(exception.getHttpStatus()).isEqualTo(status);
                    assertThat(exception.getMessage()).doesNotContain("test-secret-token");
                    assertThat(exception.getCause()).isNull();
                });
        server.verify();
    }

    @Test
    void reportsPollingTimeoutWithoutRetrying() {
        server.expect(requestTo("https://api.football-data.org/v4/matches?ids=564770"))
                .andRespond(withException(new SocketTimeoutException("test-secret-token")));
        assertThatThrownBy(() -> client.fetchMatches(List.of(564770L)))
                .isInstanceOf(FootballDataClientException.class)
                .hasMessage("Football-Data could not be reached within the configured time limits.").hasNoCause();
        server.verify();
    }

    private String matchFixture() {
        return calendar.substring(calendar.indexOf("    {", calendar.indexOf("\"matches\"")),
                calendar.lastIndexOf("\n  ]"))
                .replace("\"id\": 564770", "\"id\": 564770, \"competition\":{\"code\":\"PD\"}");
    }

    private void expectMatches(String body) {
        server.expect(requestTo("https://api.football-data.org/v4/matches?ids=564770"))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    @Test
    void calendarAndScoreRequestsShareTheSameBudget() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://api.football-data.org/v4");
        MockRestServiceServer limitedServer = MockRestServiceServer.bindTo(builder).build();
        es.codeurjc.betsphere.client.footballdata.FootballDataRequestBudget budget =
                new es.codeurjc.betsphere.client.footballdata.FootballDataRequestBudget(
                        java.time.Clock.systemUTC(), 1, java.time.Duration.ofMinutes(5));
        FootballDataClient limitedClient = new FootballDataClient(builder.build(), "test-token", new FootballDataMapper(), budget);
        limitedServer.expect(requestTo(calendarUrl())).andRespond(withSuccess(calendar, MediaType.APPLICATION_JSON));
        limitedClient.fetchCalendar("PD", 2026);
        assertThatThrownBy(() -> limitedClient.fetchMatches(List.of(564770L)))
                .isInstanceOfSatisfying(FootballDataClientException.class, exception -> assertThat(exception.getHttpStatus()).isEqualTo(429));
        limitedServer.verify();
    }

    @Test
    void providerQuotaResponseAlsoBlocksSubsequentCalendarRequestsWithoutNetworkRetries() {
        server.expect(requestTo("https://api.football-data.org/v4/matches?ids=564770"))
                .andRespond(withStatus(HttpStatusCode.valueOf(429)));
        assertThatThrownBy(() -> client.fetchMatches(List.of(564770L))).isInstanceOf(FootballDataClientException.class);
        assertThatThrownBy(() -> client.fetchCalendar("PD", 2026))
                .isInstanceOfSatisfying(FootballDataClientException.class, exception -> assertThat(exception.getHttpStatus()).isEqualTo(429));
        server.verify();
    }
}
