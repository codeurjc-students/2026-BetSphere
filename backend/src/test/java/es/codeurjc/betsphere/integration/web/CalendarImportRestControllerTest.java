package es.codeurjc.betsphere.integration.web;

import static es.codeurjc.betsphere.model.SportsDataProvider.FOOTBALL_DATA;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.NoSuchElementException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import es.codeurjc.betsphere.client.footballdata.FootballDataClientException;
import es.codeurjc.betsphere.controller.CalendarImportRestController;
import es.codeurjc.betsphere.controller.MatchSyncRestController;
import es.codeurjc.betsphere.controller.LoginRestController;
import es.codeurjc.betsphere.controller.WebController;
import es.codeurjc.betsphere.dto.importing.CalendarImportRestMapper;
import es.codeurjc.betsphere.model.Team;
import es.codeurjc.betsphere.model.User;
import es.codeurjc.betsphere.model.importing.CalendarImportIssue;
import es.codeurjc.betsphere.model.importing.CalendarImportIssueReason;
import es.codeurjc.betsphere.model.importing.CalendarImportResult;
import es.codeurjc.betsphere.model.importing.CompetitionMappingResult;
import es.codeurjc.betsphere.model.importing.MatchSyncResult;
import es.codeurjc.betsphere.model.importing.MatchSyncOutcome;
import es.codeurjc.betsphere.model.importing.MatchSyncControl;
import es.codeurjc.betsphere.model.importing.TeamImportReview;
import es.codeurjc.betsphere.model.importing.TeamResolutionResult;
import es.codeurjc.betsphere.model.importing.TeamResolutionStatus;
import es.codeurjc.betsphere.security.RepositoryUserDetailsService;
import es.codeurjc.betsphere.security.SecurityConfig;
import es.codeurjc.betsphere.security.jwt.JwtTokenProvider;
import es.codeurjc.betsphere.security.jwt.UserLoginService;
import es.codeurjc.betsphere.service.CalendarImportService;
import es.codeurjc.betsphere.service.MatchSyncService;
import es.codeurjc.betsphere.service.MatchSyncControlService;
import es.codeurjc.betsphere.service.CompetitionImportService;
import es.codeurjc.betsphere.service.UserService;
import es.codeurjc.betsphere.service.CompetitionMappingResetService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.http.Cookie;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest({CalendarImportRestController.class, MatchSyncRestController.class, LoginRestController.class, WebController.class,
        es.codeurjc.betsphere.controller.TeamStatisticsRestController.class})
@Import({SecurityConfig.class, CalendarImportRestMapper.class, es.codeurjc.betsphere.dto.TeamStatisticsMapperImpl.class})
class CalendarImportRestControllerTest {
    @MockitoBean private es.codeurjc.betsphere.service.TeamStatisticsService statistics;

    @Test
    void statisticsArePublicAndUseExplicitCompetitionAndSeasonWithoutExposingEntities() throws Exception {
        Team team = new Team(); team.setId(7L);
        es.codeurjc.betsphere.model.Sport sport = new es.codeurjc.betsphere.model.Sport("Football", null);
        sport.setScoreRule(es.codeurjc.betsphere.model.ScoreRule.FOOTBALL);
        es.codeurjc.betsphere.model.Competition league = new es.codeurjc.betsphere.model.Competition("La Liga", "Spain", sport, null);
        league.setId(10L);
        es.codeurjc.betsphere.model.TeamStatistics summary = new es.codeurjc.betsphere.model.TeamStatistics(team, league, 2026);
        when(statistics.find(7L, 10L, 2026)).thenReturn(summary);
        mvc.perform(get("/api/v1/teams/7/statistics?competitionId=10&season=2026"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.season").value(2026))
                .andExpect(jsonPath("$.hasResults").value(false)).andExpect(jsonPath("$.goalsFor").value(0))
                .andExpect(jsonPath("$.team").doesNotExist()).andExpect(jsonPath("$.competition").doesNotExist());
        when(statistics.scopes(7L)).thenReturn(List.of(summary));
        mvc.perform(get("/api/v1/teams/7/statistics/scopes")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].competitionName").value("La Liga"));
        verify(statistics).find(7L, 10L, 2026);
    }

    @Test
    void statisticsValidateParametersAndUnknownResourcesWithoutAuthenticationRedirects() throws Exception {
        mvc.perform(get("/api/v1/teams/7/statistics?competitionId=10&season=wrong")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/teams/7/statistics?competitionId=10")).andExpect(status().isBadRequest());
        when(statistics.find(7L, 10L, 999)).thenThrow(new IllegalArgumentException("Invalid season"));
        mvc.perform(get("/api/v1/teams/7/statistics?competitionId=10&season=999")).andExpect(status().isBadRequest());
        when(statistics.scopes(99L)).thenThrow(new NoSuchElementException("Team not found"));
        mvc.perform(get("/api/v1/teams/99/statistics/scopes")).andExpect(status().isNotFound());
    }

    @Test
    void statisticsBackfillRequiresAdministratorAndCsrfAndReturnsABoundedCursorReport() throws Exception {
        String path = "/api/v1/admin/statistics/backfill?competitionId=10&season=2026";
        mvc.perform(mutation(HttpMethod.POST, path, "", "{}")).andExpect(status().isUnauthorized());
        mvc.perform(mutation(HttpMethod.POST, path, "user-token", "{}")).andExpect(status().isForbidden());
        mvc.perform(post(path).header("Authorization", "Bearer admin-token")).andExpect(status().isForbidden());
        verifyNoInteractions(statistics);
        when(statistics.backfill(10L, 2026, 0L, 100)).thenReturn(new es.codeurjc.betsphere.model.StatisticsBackfillResult(2, 9L, false));
        mvc.perform(mutation(HttpMethod.POST, path, "admin-token", "{}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.nextAfterId").value(9)).andExpect(jsonPath("$.hasMore").value(false));
        verify(statistics).backfill(10L, 2026, 0L, 100);
        mvc.perform(mutation(HttpMethod.POST, "/api/v1/admin/statistics/backfill", "admin-token", "{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void savedSeasonsRequireAnAdministratorAndReturnOnlyYears() throws Exception {
        String path = "/api/v1/admin/statistics/seasons?competitionId=10";
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", "Bearer user-token")).andExpect(status().isForbidden());
        verifyNoInteractions(statistics);
        when(statistics.seasons(10L)).thenReturn(List.of(2026, 2025));
        mvc.perform(get(path).header("Authorization", "Bearer admin-token")).andExpect(status().isOk())
                .andExpect(content().json("[2026,2025]"));
    }

    @Test
    void resetPreviewAndDeletionRequireAdministratorAndDeletionRequiresCsrf() throws Exception {
        mvc.perform(get(BASE + "/mapping/reset-preview")).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/mapping/reset-preview").header("Authorization", "Bearer user-token"))
                .andExpect(status().isForbidden());
        mvc.perform(mutation(HttpMethod.DELETE, BASE + "/mapping", "", "{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(mutation(HttpMethod.DELETE, BASE + "/mapping", "user-token", "{}"))
                .andExpect(status().isForbidden());
        mvc.perform(MockMvcRequestBuilders.delete(BASE + "/mapping").header("Authorization", "Bearer admin-token")
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(resets);
    }

    @Test
    void administratorReviewsAndExplicitlyConfirmsAReset() throws Exception {
        when(resets.preview(10L)).thenReturn(new es.codeurjc.betsphere.model.importing.MappingResetPreview(
                10L, "Bundesliga", FOOTBALL_DATA, "SA", "confirmation", List.of(20L, 21L), java.util.Map.of(7L, "Optional team")));
        mvc.perform(get(BASE + "/mapping/reset-preview").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.competitionCode").value("SA"))
                .andExpect(jsonPath("$.importedMatchIds.length()").value(2))
                .andExpect(jsonPath("$.detachableTeams['7']").value("Optional team"));
        mvc.perform(mutation(HttpMethod.DELETE, BASE + "/mapping", "admin-token",
                "{\"confirmationToken\":\"confirmation\",\"confirmedCode\":\"SA\",\"detachTeamIds\":[7]}"))
                .andExpect(status().isNoContent());
        verify(resets).reset(10L, "confirmation", "SA", List.of(7L));
    }

    @Test
    void staleCleanupReturnsConflictWithoutLeakingStorageDetails() throws Exception {
        org.mockito.Mockito.doThrow(new IllegalStateException("The competition changed. Review again."))
                .when(resets).reset(10L, "old", "SA", List.of());
        mvc.perform(mutation(HttpMethod.DELETE, BASE + "/mapping", "admin-token",
                "{\"confirmationToken\":\"old\",\"confirmedCode\":\"SA\",\"detachTeamIds\":[]}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.error").value(containsString("changed")));
    }

    @Test
    void directImportPageNavigationReachesTheSpaShellWithoutABearerHeader() throws Exception {
        mvc.perform(get("/admin/imports"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl("/index.html"));
        mvc.perform(get("/admin/statistics"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl("/index.html"));
    }

    private static final String BASE = "/api/v1/admin/imports/competitions/10";
    @Autowired private WebApplicationContext context;
    @Autowired private FilterChainProxy securityChain;
    private MockMvc mvc;
    @MockitoBean private CompetitionImportService competitions;
    @MockitoBean private CalendarImportService calendars;
    @MockitoBean private MatchSyncService synchronization;
    @MockitoBean private MatchSyncControlService syncControls;
    @MockitoBean private CompetitionMappingResetService resets;
    @MockitoBean private UserService users;
    @MockitoBean private JwtTokenProvider tokens;
    @MockitoBean private RepositoryUserDetailsService userDetails;
    @MockitoBean private UserLoginService login;
    private final JsonMapper json = JsonMapper.builder().build();
    private User administrator;
    private static final String SYNC = "/api/v1/admin/imports/matches/sync";
    private static final String SYNC_CONTROL = "/api/v1/admin/imports/matches/10/sync-control";

    @Test
    void synchronizationControlRequiresAdministratorAndCsrfForWrites() throws Exception {
        mvc.perform(get(SYNC_CONTROL)).andExpect(status().isUnauthorized());
        mvc.perform(get(SYNC_CONTROL).header("Authorization", "Bearer user-token")).andExpect(status().isForbidden());
        mvc.perform(mutation(HttpMethod.PUT, SYNC_CONTROL, "", "{\"paused\":true}")).andExpect(status().isUnauthorized());
        mvc.perform(mutation(HttpMethod.PUT, SYNC_CONTROL, "user-token", "{\"paused\":true}")).andExpect(status().isForbidden());
        mvc.perform(put(SYNC_CONTROL).header("Authorization", "Bearer admin-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"paused\":true}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(syncControls, synchronization);
    }

    @Test
    void administratorCanReadPauseAndExplicitlyResumeWithoutSynchronizing() throws Exception {
        java.time.Instant syncedAt = java.time.Instant.parse("2026-12-08T12:00:00Z");
        when(syncControls.getControl(10L)).thenReturn(new MatchSyncControl(10L, false, syncedAt, "FOOTBALL_DATA", false));
        mvc.perform(get(SYNC_CONTROL).header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paused").value(false))
                .andExpect(jsonPath("$.lastSuccessfulSyncAt").value("2026-12-08T12:00:00Z"));
        when(syncControls.setPaused(10L, true)).thenReturn(new MatchSyncControl(10L, true, syncedAt, "FOOTBALL_DATA", true));
        mvc.perform(mutation(HttpMethod.PUT, SYNC_CONTROL, "admin-token", "{\"paused\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.matchId").value(10)).andExpect(jsonPath("$.paused").value(true));
        when(syncControls.setPaused(10L, false)).thenReturn(new MatchSyncControl(10L, false, syncedAt, "FOOTBALL_DATA", false));
        mvc.perform(mutation(HttpMethod.PUT, SYNC_CONTROL, "admin-token", "{\"paused\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paused").value(false));
        verifyNoInteractions(synchronization);
    }

    @Test
    void synchronizationControlRejectsImplicitValuesAndUsesTheSharedErrorHandler() throws Exception {
        mvc.perform(mutation(HttpMethod.PUT, SYNC_CONTROL, "admin-token", "{}"))
                .andExpect(status().isUnprocessableContent());
        verifyNoInteractions(syncControls);
        when(syncControls.getControl(10L)).thenThrow(new NoSuchElementException("No mapping"));
        mvc.perform(get(SYNC_CONTROL).header("Authorization", "Bearer admin-token"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.error").value("No mapping"));
    }

    @BeforeEach
    void setUp() {
        // Register the real security chain once. JwtRequestFilter already belongs to that chain.
        mvc = MockMvcBuilders.webAppContextSetup(context).addFilters(securityChain).build();
        configureToken("admin-token", "admin@betsphere.test", "ADMIN");
        configureToken("user-token", "user@betsphere.test", "USER");
        administrator = new User();
        administrator.setId(7L);
        administrator.setUsername("authenticated-admin");
        when(users.getByEmail("admin@betsphere.test")).thenReturn(administrator);
    }

    @Test
    void anonymousAndOrdinaryUsersCannotReadOrWriteImportOperations() throws Exception {
        mvc.perform(get(BASE + "/mapping")).andExpect(status().isUnauthorized());
        mvc.perform(get(BASE + "/mapping").header("Authorization", "Bearer user-token"))
                .andExpect(status().isForbidden());
        for (String token : List.of("", "user-token")) {
            int expected = token.isEmpty() ? 401 : 403;
            mvc.perform(mutation(HttpMethod.PUT, BASE + "/mapping", token,
                    "{\"provider\":\"FOOTBALL_DATA\",\"competitionCode\":\"PD\"}"))
                    .andExpect(status().is(expected));
            mvc.perform(mutation(HttpMethod.POST, BASE + "/calendar", token, "{\"season\":2026}"))
                    .andExpect(status().is(expected));
            mvc.perform(mutation(HttpMethod.PUT, BASE + "/teams/81", token, "{\"teamId\":20}"))
                    .andExpect(status().is(expected));
        }
        verifyNoInteractions(competitions, calendars, users);
    }

    @Test
    void administratorStillNeedsCsrfForWrites() throws Exception {
        mvc.perform(post(BASE + "/calendar").header("Authorization", "Bearer admin-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"season\":2026}"))
                .andExpect(status().isForbidden()).andExpect(header().string("X-CSRF-Error", "invalid-token"));
        verifyNoInteractions(calendars, users);
    }

    @Test
    void administratorCanReadAndConfigureTheMappingWithCreationLocation() throws Exception {
        when(competitions.configureMapping(10L, FOOTBALL_DATA, "PD"))
                .thenReturn(new CompetitionMappingResult(10L, FOOTBALL_DATA, "PD", true));
        mvc.perform(mutation(HttpMethod.PUT, BASE + "/mapping", "admin-token",
                "{\"provider\":\"FOOTBALL_DATA\",\"competitionCode\":\"PD\"}"))
                .andExpect(status().isCreated()).andExpect(header().string("Location", "http://localhost" + BASE + "/mapping"))
                .andExpect(jsonPath("$.competitionId").value(10)).andExpect(jsonPath("$.provider").value("FOOTBALL_DATA"));
        when(competitions.configureMapping(10L, FOOTBALL_DATA, "PD"))
                .thenReturn(new CompetitionMappingResult(10L, FOOTBALL_DATA, "PD", false));
        mvc.perform(mutation(HttpMethod.PUT, BASE + "/mapping", "admin-token",
                "{\"provider\":\"FOOTBALL_DATA\",\"competitionCode\":\"PD\"}"))
                .andExpect(status().isOk());
        when(competitions.getMapping(10L)).thenReturn(new CompetitionMappingResult(10L, FOOTBALL_DATA, "PD", false));
        mvc.perform(get(BASE + "/mapping").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.competitionCode").value("PD"))
                .andExpect(jsonPath("$.created").doesNotExist());
    }

    @Test
    void importUsesTheAuthenticatedAuthorAndReturnsOnlyResponseDtos() throws Exception {
        CalendarImportIssue issue = new CalendarImportIssue(100L, CalendarImportIssueReason.TEAM_REVIEW_REQUIRED,
                List.of(new TeamImportReview("81", "Barcelona", List.of(20L, 21L))));
        when(calendars.importCalendar(10L, 2026, administrator))
                .thenReturn(new CalendarImportResult(10L, 2026, 2, 1, 3, List.of(issue)));

        mvc.perform(mutation(HttpMethod.POST, BASE + "/calendar", "admin-token",
                "{\"season\":2026,\"authorId\":999,\"lastModifiedBy\":\"forged\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.created").value(2))
                .andExpect(jsonPath("$.unchanged").value(3))
                .andExpect(jsonPath("$.pending[0].reason").value("TEAM_REVIEW_REQUIRED"))
                .andExpect(jsonPath("$.pending[0].teams[0].candidateTeamIds[1]").value(21))
                .andExpect(content().string(not(containsString("authenticated-admin"))));
        verify(calendars).importCalendar(10L, 2026, administrator);
        verify(users).getByEmail("admin@betsphere.test");
    }

    @Test
    void missingSeasonAndMalformedJsonNeverStartAnImport() throws Exception {
        mvc.perform(mutation(HttpMethod.POST, BASE + "/calendar", "admin-token", "{}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(mutation(HttpMethod.POST, BASE + "/calendar", "admin-token", "not-json"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(calendars);
    }

    @Test
    void explicitTeamLinkDoesNotSerializeTheTeamEntity() throws Exception {
        Team team = new Team("Curated name", "Spain", null);
        team.setId(20L);
        when(competitions.linkExistingTeam(10L, "81", 20L))
                .thenReturn(new TeamResolutionResult(TeamResolutionStatus.LINKED, team, List.of()));

        mvc.perform(mutation(HttpMethod.PUT, BASE + "/teams/81", "admin-token", "{\"teamId\":20}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.teamId").value(20))
                .andExpect(jsonPath("$.status").value("LINKED"))
                .andExpect(jsonPath("$.team").doesNotExist()).andExpect(jsonPath("$.competitions").doesNotExist());
    }

    @Test
    void domainAndConcurrentReferenceFailuresHaveControlledHttpResponses() throws Exception {
        when(competitions.getMapping(10L)).thenThrow(new NoSuchElementException("No mapping"));
        mvc.perform(get(BASE + "/mapping").header("Authorization", "Bearer admin-token"))
                .andExpect(status().isNotFound());
        when(competitions.configureMapping(eq(10L), any(), any()))
                .thenThrow(new IllegalStateException("Already mapped"));
        mvc.perform(mutation(HttpMethod.PUT, BASE + "/mapping", "admin-token",
                "{\"provider\":\"FOOTBALL_DATA\",\"competitionCode\":\"PD\"}"))
                .andExpect(status().isConflict());
        when(competitions.linkExistingTeam(10L, "81", 20L))
                .thenThrow(new DataIntegrityViolationException("private SQL connection details"));
        mvc.perform(mutation(HttpMethod.PUT, BASE + "/teams/81", "admin-token", "{\"teamId\":20}"))
                .andExpect(status().isConflict()).andExpect(content().string(not(containsString("private SQL"))));
    }

    @ParameterizedTest
    @CsvSource({"401,502", "403,422", "404,422", "429,503", "500,502"})
    void providerFailuresDoNotMasqueradeAsUserAuthenticationFailures(int upstream, int expected) throws Exception {
        when(calendars.importCalendar(10L, 2026, administrator))
                .thenThrow(new FootballDataClientException("Provider unavailable", upstream));

        mvc.perform(mutation(HttpMethod.POST, BASE + "/calendar", "admin-token", "{\"season\":2026}"))
                .andExpect(status().is(expected)).andExpect(jsonPath("$.error").value("Provider unavailable"));
    }

    @Test
    void synchronizationRequiresAnAdministratorAndCsrf() throws Exception {
        mvc.perform(mutation(HttpMethod.POST, SYNC, "", "{\"matchIds\":[10,11]}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(mutation(HttpMethod.POST, SYNC, "user-token", "{\"matchIds\":[10,11]}"))
                .andExpect(status().isForbidden());
        mvc.perform(post(SYNC).header("Authorization", "Bearer admin-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"matchIds\":[10,11]}"))
                .andExpect(status().isForbidden()).andExpect(header().string("X-CSRF-Error", "invalid-token"));
        verifyNoInteractions(synchronization, users);
    }

    @Test
    void synchronizationUsesTheSessionAuthorAndReturnsAPerMatchReportWithoutEntities() throws Exception {
        when(synchronization.synchronizeBatch(List.of(10L, 11L, 12L), administrator)).thenReturn(List.of(
                new MatchSyncResult(10L, MatchSyncOutcome.UPDATED),
                new MatchSyncResult(11L, MatchSyncOutcome.MISSING_FROM_FEED),
                new MatchSyncResult(12L, MatchSyncOutcome.CONFLICT)));

        mvc.perform(mutation(HttpMethod.POST, SYNC, "admin-token",
                "{\"matchIds\":[10,11,12],\"authorId\":999,\"lastModifiedBy\":\"forged\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].matchId").value(10)).andExpect(jsonPath("$[0].outcome").value("UPDATED"))
                .andExpect(jsonPath("$[1].outcome").value("MISSING_FROM_FEED"))
                .andExpect(jsonPath("$[2].outcome").value("CONFLICT"))
                .andExpect(jsonPath("$[0].match").doesNotExist())
                .andExpect(content().string(not(containsString("authenticated-admin"))));
        verify(synchronization).synchronizeBatch(List.of(10L, 11L, 12L), administrator);
        verify(users).getByEmail("admin@betsphere.test");
    }

    @Test
    void synchronizationRejectsAMissingSelectionAndMalformedJsonBeforeCallingTheService() throws Exception {
        mvc.perform(mutation(HttpMethod.POST, SYNC, "admin-token", "{}"))
                .andExpect(status().isUnprocessableContent());
        mvc.perform(mutation(HttpMethod.POST, SYNC, "admin-token", "not-json"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(synchronization, users);
    }

    @Test
    void anEmptySynchronizationSelectionReturnsAnEmptyReport() throws Exception {
        when(synchronization.synchronizeBatch(List.of(), administrator)).thenReturn(List.of());
        mvc.perform(mutation(HttpMethod.POST, SYNC, "admin-token", "{\"matchIds\":[]}"))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    void synchronizationHasControlledResponsesForInvalidIdsAndMissingMappings() throws Exception {
        when(synchronization.synchronizeBatch(List.of(-1L), administrator)).thenThrow(new IllegalArgumentException("Invalid match ID"));
        mvc.perform(mutation(HttpMethod.POST, SYNC, "admin-token", "{\"matchIds\":[-1]}"))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.error").value("Invalid match ID"));
        when(synchronization.synchronizeBatch(List.of(99L), administrator)).thenThrow(new NoSuchElementException("No mapping"));
        mvc.perform(mutation(HttpMethod.POST, SYNC, "admin-token", "{\"matchIds\":[99]}"))
                .andExpect(status().isNotFound());
        when(synchronization.synchronizeBatch(List.of(10L), administrator)).thenThrow(new IllegalStateException("Invalid feed"));
        mvc.perform(mutation(HttpMethod.POST, SYNC, "admin-token", "{\"matchIds\":[10]}"))
                .andExpect(status().isConflict());
    }

    @ParameterizedTest
    @CsvSource({"401,502", "403,422", "404,422", "429,503", "500,502"})
    void synchronizationProviderFailuresHaveControlledHttpResponses(int upstream, int expected) throws Exception {
        when(synchronization.synchronizeBatch(List.of(10L), administrator))
                .thenThrow(new FootballDataClientException("Provider unavailable", upstream));
        mvc.perform(mutation(HttpMethod.POST, SYNC, "admin-token", "{\"matchIds\":[10]}"))
                .andExpect(status().is(expected)).andExpect(jsonPath("$.error").value("Provider unavailable"));
    }

    private void configureToken(String token, String email, String role) {
        Claims claims = Jwts.claims().subject(email).add("type", "ACCESS").build();
        UserDetails details = org.springframework.security.core.userdetails.User.withUsername(email)
                .password("unused-test-password").roles(role).build();
        when(tokens.validateToken(token)).thenReturn(claims);
        when(userDetails.loadUserByUsername(email)).thenReturn(details);
    }

    private MockHttpServletRequestBuilder mutation(HttpMethod method, String path, String token, String body) throws Exception {
        MvcResult csrf = mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        JsonNode payload = json.readTree(csrf.getResponse().getContentAsString());
        Cookie cookie = csrf.getResponse().getCookie("XSRF-TOKEN");
        assertThat(cookie).isNotNull();
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, path).cookie(cookie)
                .header(payload.get("headerName").asString(), payload.get("token").asString())
                .contentType(MediaType.APPLICATION_JSON).content(body);
        if (!token.isEmpty()) request.header("Authorization", "Bearer " + token);
        return request;
    }
}
