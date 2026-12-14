import { todayDate } from "../../../app/services/match-calendar";
import { afterEach, expect, it, vi } from "vitest";
import { clientLoader as loadCompetition } from "../../../app/routes/competitions";
import { clientLoader as loadMatch } from "../../../app/routes/match";
import { clientLoader as loadMatches } from "../../../app/routes/matches";
import { clientLoader as loadSportsIndex } from "../../../app/routes/sports-index";
import { clientLoader as loadSport } from "../../../app/routes/sports";
import { clientLoader as loadTeam } from "../../../app/routes/team";
import { optionalUser } from "../../../app/services/auth-guards";

vi.mock("../../../app/services/auth-guards", () => ({ optionalUser: vi.fn() }));

afterEach(() => {
  vi.unstubAllGlobals();
  vi.resetAllMocks();
});

const sport = (id: string) => loadSport({ params: { id } } as Parameters<typeof loadSport>[0]);
const competition = (id: string) => loadCompetition({ params: { id } } as Parameters<typeof loadCompetition>[0]);
const match = (id: string) => loadMatch({ params: { id }, request: new Request(`http://localhost/match/${id}`) } as Parameters<typeof loadMatch>[0]);
const team = (id: string) => loadTeam({ params: { id }, request: new Request(`http://localhost/team/${id}`) } as Parameters<typeof loadTeam>[0]);

it.each([
  { resource: "sport", load: sport },
  { resource: "competition", load: competition },
  { resource: "match", load: match },
  { resource: "team", load: team },
])("rejects an invalid $resource ID before requesting data", async ({ load }) => {
  const fetchMock = vi.fn<typeof fetch>();
  vi.stubGlobal("fetch", fetchMock);

  await expect(load("not-an-id")).rejects.toMatchObject({ status: 400 });
  expect(fetchMock).not.toHaveBeenCalled();
  expect(optionalUser).not.toHaveBeenCalled();
});

it("loads the sport catalog for the home page", async () => {
  const sports = [{ id: 1, name: "Football" }];
  const matches = [{ id: 2, homeTeam: "Barcelona", awayTeam: "Real Madrid" }];
  vi.stubGlobal("fetch", vi.fn<typeof fetch>()
    .mockResolvedValueOnce(Response.json({ content: sports }))
    .mockResolvedValueOnce(Response.json({ content: matches })));

  await expect(loadSportsIndex()).resolves.toEqual({ sports, matches });
});

it("keeps the sports catalog available if the schedule request fails", async () => {
  const sports = [{ id: 1, name: "Football" }];
  vi.stubGlobal("fetch", vi.fn<typeof fetch>()
    .mockResolvedValueOnce(Response.json({ content: sports }))
    .mockResolvedValueOnce(new Response(null, { status: 503 })));

  await expect(loadSportsIndex()).resolves.toEqual({ sports, matches: null });
});

it.each([
  { resource: "sports", load: sport },
  { resource: "competitions", load: competition },
])("loads the $resource detail for the URL parameter", async ({ resource, load }) => {
  const item = { id: 12, name: "Catalog entry" };
  const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(Response.json(item));
  vi.stubGlobal("fetch", fetchMock);

  await expect(load("12")).resolves.toEqual(item);
  expect(fetchMock.mock.calls.map(([input]) => input)).toEqual([`/api/v1/${resource}/12`]);
});

it("loads match details for an anonymous visitor", async () => {
  const fixture = { id: 12, homeOdds: 2.1 };
  vi.stubGlobal("fetch", vi.fn<typeof fetch>().mockResolvedValue(Response.json(fixture)));
  vi.mocked(optionalUser).mockResolvedValue(null);

  await expect(match("12")).resolves.toEqual({ match: fixture, user: null, comparison: { matchId: 12, data: null, failed: false } });
});

it("selects the competition that contains the requested team", async () => {
  const selectedTeam = { id: 12, name: "Barcelona" };
  const selectedCompetition = { id: 2, name: "La Liga", teams: [selectedTeam], matches: [] };
  const fetchMock = vi.fn<typeof fetch>()
    .mockResolvedValueOnce(Response.json(selectedTeam))
    .mockResolvedValueOnce(Response.json({ content: [{ id: 1, teams: [{ id: 13 }], matches: [] }, selectedCompetition] }))
    .mockResolvedValueOnce(Response.json([]));
  vi.stubGlobal("fetch", fetchMock);

  await expect(team("12")).resolves.toEqual({ team: selectedTeam, competition: selectedCompetition, matches: [],
    statistics: { scopes: [], competitionId: undefined, season: undefined, data: null, failed: false } });
});

it("loads the team's saved matches by participant ID across competitions, including renamed teams", async () => {
  const selectedTeam = { id: 12, name: "Local Barcelona" };
  const homeMatch = { id: 101, homeTeamId: 12, awayTeamId: 13, homeTeam: "Old name" };
  const awayMatch = { id: 102, homeTeamId: 14, awayTeamId: 12 };
  const unrelated = { id: 103, homeTeamId: 14, awayTeamId: 13 };
  vi.stubGlobal("fetch", vi.fn<typeof fetch>()
    .mockResolvedValueOnce(Response.json(selectedTeam))
    .mockResolvedValueOnce(Response.json({ content: [
      { id: 2, teams: [selectedTeam], matches: [homeMatch, unrelated] },
      { id: 3, teams: [selectedTeam], matches: [awayMatch] },
    ] })));
  expect((await team("12")).matches).toEqual([homeMatch, awayMatch]);
});

it.each([
  { query: "?page=2", expectedPage: 2 },
  { query: "?page=-3", expectedPage: 0 },
])("requests page $expectedPage for the matches URL with $query", async ({ query, expectedPage }) => {
  const fetchMock = vi.fn<typeof fetch>().mockResolvedValue(Response.json({ content: [], number: expectedPage }));
  vi.stubGlobal("fetch", fetchMock);
  const request = new Request(`http://localhost/matches${query}`);

  await expect(loadMatches({ request } as Parameters<typeof loadMatches>[0])).resolves.toMatchObject({ number: expectedPage });
  const search = new URL(String(fetchMock.mock.calls[0][0]), "http://localhost").searchParams;
  expect(search.get("page")).toBe(String(expectedPage));
  expect(search.get("size")).toBe("10");
  expect(search.get("date")).toBe(todayDate());
  expect(search.getAll("sort")).toEqual(["matchDate,asc", "id,asc"]);
});
