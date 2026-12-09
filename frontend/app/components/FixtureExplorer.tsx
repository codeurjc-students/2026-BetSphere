import { useLiveData, isOngoing } from "../hooks/useLiveData";
import { useState } from "react";
import { Link } from "react-router";
import type { MatchDTO } from "../dtos/MatchDTO";
import { formatDateTime } from "../services/format-date";
import { formatOdds } from "../services/format-odds";
import LoadMore from "./LoadMore";
import { scoreSummary } from "../services/match-lifecycle";

const statuses = ["All", "Upcoming", "Finished"] as const;
const PAGE_SIZE = 10;
export type FixtureStatus = typeof statuses[number];

type RemoteSearch = {
  query: string;
  filter: FixtureStatus;
  onChange: (query: string, filter: FixtureStatus) => void;
};

export default function FixtureExplorer({
  matches: initialMatches, refreshMatches, date = null, emptyMessage, showStatusFilters = true, initialFilter = "All", remoteSearch,
}: {
  matches: MatchDTO[];
  refreshMatches?: (signal: AbortSignal) => Promise<MatchDTO[]>;
  initialFilter?: FixtureStatus;
  date?: string | null;
  showStatusFilters?: boolean;
  emptyMessage?: string;
  remoteSearch?: RemoteSearch;
}) {
  const live = useLiveData(initialMatches, signal => refreshMatches!(signal), rows => Boolean(refreshMatches) && rows.some(isOngoing));
  const matches = live.data;
  const [localFilter, setLocalFilter] = useState(initialFilter);
  const [localQuery, setLocalQuery] = useState("");
  const [pagination, setPagination] = useState({ date, limit: PAGE_SIZE });
  const visibleLimit = pagination.date === date ? pagination.limit : PAGE_SIZE;
  const filter = date ? "All" : remoteSearch?.filter ?? localFilter;
  const query = remoteSearch?.query ?? localQuery;
  const changeFilters = remoteSearch?.onChange ?? ((text, status) => {
    setLocalQuery(text);
    setLocalFilter(status);
    setPagination({ date, limit: PAGE_SIZE });
  });
  const search = query.trim().toLowerCase();
  const filteredMatches = remoteSearch ? matches : matches.filter((match) => {
    if (date && match.matchDate.slice(0, 10) !== date) return false;
    const finished = match.gameStatus === "FINISHED";
    const upcoming = match.gameStatus === "SCHEDULED";
    return (filter === "All" || (filter === "Upcoming" ? upcoming : finished))
      && `${match.homeTeam} ${match.awayTeam}`.toLowerCase().includes(search);
  }).sort((left, right) => left.matchDate.localeCompare(right.matchDate) || left.id - right.id);
  const visible = remoteSearch ? filteredMatches : filteredMatches.slice(0, visibleLimit);

  return (
    <div className="fixture-explorer">
      {live.failed && <p role="status" className="text-warning small">Could not refresh. Showing the last available scores; retrying automatically.</p>}
      <div className="explorer-toolbar">
        {showStatusFilters && <div className="segmented" role="group" aria-label="Match status">
          {statuses.map((status) => (
            <button key={status} type="button" aria-pressed={status === filter} onClick={() => changeFilters(query, status)}>
              {status}
            </button>
          ))}
        </div>}
        <label className="search-field">
          <span aria-hidden="true">⌕</span>
          <span className="visually-hidden">Find a team</span>
          <input type="search" placeholder="Find a team" value={query} onChange={(event) => changeFilters(event.target.value, filter)} />
        </label>
      </div>
      <p className="result-count" aria-live="polite">
        {filteredMatches.length} {filteredMatches.length === 1 ? "match" : "matches"}
      </p>
      {visible.length ? (
        <div className="fixture-programme">
          {visible.map((match) => (
            <Link className="programme-row" to={`/match/${match.id}`} key={match.id}
              aria-label={`${match.homeTeam} vs ${match.awayTeam}`} aria-describedby={`fixture-status-${match.id} fixture-odds-${match.id}${match.score ? ` fixture-score-${match.id}` : ""}`}>
              <span className="programme-meta">
                <time dateTime={match.matchDate}>{formatDateTime(match.matchDate)}</time>
                <span className="match-status" id={`fixture-status-${match.id}`}>{match.gameStatus.replaceAll("_", " ")}</span>
                {match.score && <strong><span aria-hidden="true">{scoreSummary(match.score)}</span><span className="visually-hidden" id={`fixture-score-${match.id}`}>{`Score ${scoreSummary(match.score)}`}</span></strong>}
              </span>
              <span className="programme-teams">
                <span>{match.homeTeamLogoUrl && <img src={match.homeTeamLogoUrl} alt="" />}{match.homeTeam}</span>
                <span>{match.awayTeamLogoUrl && <img src={match.awayTeamLogoUrl} alt="" />}{match.awayTeam}</span>
              </span>
              <span className="programme-odds" id={`fixture-odds-${match.id}`}>
                <span className="visually-hidden">Reference odds. </span>
                {([
                  ["1", "Home", match.homeOdds],
                  ["X", "Draw", match.drawOdds],
                  ["2", "Away", match.awayOdds],
                ] as const).map(([label, name, value]) => (
                  <span className="programme-odd" key={label}>
                    <span aria-hidden="true">{label}</span>
                    <span className="visually-hidden">{name} </span>
                    <strong>{formatOdds(value)}</strong>
                  </span>
                ))}
              </span>
            </Link>
          ))}
        </div>
      ) : (
        <div className="empty-panel">
          <p>{emptyMessage ?? (filter === "Upcoming" && !search ? "No upcoming matches." : "No matches available.")}</p>
          {(filter !== "All" || query) && (
            <button type="button" className="btn btn-outline-light" onClick={() => changeFilters("", "All")}>
              Clear filters
            </button>
          )}
        </div>
      )}
      {!remoteSearch && visible.length < filteredMatches.length && (
        <LoadMore onClick={() => setPagination({ date, limit: visibleLimit + PAGE_SIZE })} />
      )}
    </div>
  );
}
