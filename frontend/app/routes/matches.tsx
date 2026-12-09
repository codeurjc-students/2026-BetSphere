import MatchCalendar from "../components/MatchCalendar";
import { selectedCalendarDate } from "../services/match-calendar";
import { useLiveData, isOngoing } from "../hooks/useLiveData";
import type { Route } from "./+types/matches";
import { useFetcher, useLocation, useNavigation, useSearchParams } from "react-router";
import FixtureExplorer, { type FixtureStatus } from "../components/FixtureExplorer";
import { useState } from "react";
import LoadMore from "../components/LoadMore";
import { getMatchesPage } from "../services/match-service";

const PAGE_SIZE = 10;
const API_STATUSES = { All: undefined, Upcoming: "SCHEDULED", Finished: "FINISHED" } as const;

function readFilters(params: URLSearchParams): { query: string; filter: FixtureStatus; date: string | null } {
  const status = params.get("status");
  const date = selectedCalendarDate(params);
  return {
    query: params.get("q") ?? "", date,
    filter: date ? "All" : status === "upcoming" ? "Upcoming" : status === "finished" ? "Finished" : "All",
  };
}

export async function clientLoader({ request }: Route.ClientLoaderArgs) {
  const url = new URL(request.url);
  const page = Number(url.searchParams.get("page") ?? 0);
  const filters = readFilters(url.searchParams);
  const data = await getMatchesPage(Number.isSafeInteger(page) && page > 0 ? page : 0, PAGE_SIZE, {
    query: filters.query, status: API_STATUSES[filters.filter], date: filters.date ?? undefined, signal: request.signal,
  });
  return { ...data, filters };
}

export default function MatchList({ loaderData }: Route.ComponentProps) {
  const fetcher = useFetcher<typeof clientLoader>();
  const location = useLocation();
  const navigation = useNavigation();
  const [params, setParams] = useSearchParams();
  const pending = navigation.location?.pathname === location.pathname ? navigation.location : undefined;
  const { query, filter, date } = pending ? readFilters(new URLSearchParams(pending.search)) : loaderData.filters;
  const [list, setList] = useState({ loaderData, response: fetcher.data, matches: loaderData.content, page: loaderData });
  const live = useLiveData(list, async signal => {
    const pages = await Promise.all(Array.from({ length: list.page.number + 1 }, (_, index) => getMatchesPage(index, PAGE_SIZE, {
      query: loaderData.filters.query, status: API_STATUSES[loaderData.filters.filter], date: loaderData.filters.date ?? undefined, signal,
    })));
    return { ...list, matches: [...new Map(pages.flatMap(result => result.content).map(row => [row.id, row])).values()],
      page: { ...pages[pages.length - 1], filters: loaderData.filters } };
  }, value => value.matches.some(isOngoing));
  if (loaderData !== list.loaderData) {
    setList({ loaderData, response: fetcher.data, matches: loaderData.content, page: loaderData });
  } else if (fetcher.data && fetcher.data !== list.response) {
    const next = fetcher.data;
    if (next.number === live.data.page.number + 1 && next.filters.query === loaderData.filters.query
      && next.filters.filter === loaderData.filters.filter && next.filters.date === loaderData.filters.date) {
      const loadedIds = new Set(live.data.matches.map((match) => match.id));
      const matches = [...live.data.matches, ...next.content.filter((match) => !loadedIds.has(match.id))];
      setList({ loaderData, response: next, matches, page: next });
    } else {
      setList({ ...list, response: next });
    }
  }
  const { matches, page } = live.data;

  function changeDate(nextDate: string | null) {
    const next = new URLSearchParams(pending?.search ?? params);
    next.set("date", nextDate ?? "all");
    next.delete("page");
    next.delete("status");
    setParams(next, { preventScrollReset: true });
  }

  function changeFilters(nextQuery: string, nextFilter: FixtureStatus) {
    const next = new URLSearchParams(pending?.search ?? params);
    next.delete("page");
    next.set("date", date ?? "all");
    if (nextQuery) next.set("q", nextQuery);
    else next.delete("q");
    if (nextFilter === "All") next.delete("status");
    else next.set("status", nextFilter.toLowerCase());
    setParams(next, { replace: true, preventScrollReset: true });
  }

  function loadNextPage() {
    const next = new URLSearchParams(params);
    next.set("date", date ?? "all");
    next.set("page", String(page.number + 1));
    void fetcher.load(`${location.pathname}?${next}`);
  }

  return (
    <main className="container-xl arena-page">
      <header className="arena-hero schedule-hero">
        <h1 className="page-title">Matches</h1>
        <p>Today’s fixtures, one day at a time. Search a team or browse the full schedule.</p>
      </header>
      <MatchCalendar date={date} onChange={changeDate} busy={Boolean(pending)} />
      {live.failed && <p role="status" className="text-warning small">Could not refresh. Showing the last available scores; retrying automatically.</p>}
      <FixtureExplorer matches={matches} showStatusFilters={!date} emptyMessage={date ? "No fixtures for this day. Choose another date or open All dates." : undefined} remoteSearch={{ query, filter, onChange: changeFilters }} />
      {!page.last && <LoadMore loading={Boolean(pending) || fetcher.state !== "idle"} onClick={loadNextPage} />}
    </main>
  );
}
