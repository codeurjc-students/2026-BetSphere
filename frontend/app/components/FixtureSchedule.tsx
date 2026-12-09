import { useSearchParams } from "react-router";
import type { MatchDTO } from "../dtos/MatchDTO";
import { selectedCalendarDate } from "../services/match-calendar";
import MatchCalendar from "./MatchCalendar";
import FixtureExplorer from "./FixtureExplorer";

/** Competition/team endpoints already provide their complete saved collection. */
export default function FixtureSchedule({ matches, refreshMatches }: {
    matches: MatchDTO[]; refreshMatches: (signal: AbortSignal) => Promise<MatchDTO[]>;
}) {
    const [params, setParams] = useSearchParams();
    const date = selectedCalendarDate(params);
    function changeDate(nextDate: string | null) {
        const next = new URLSearchParams(params);
        next.set("date", nextDate ?? "all");
        next.delete("view");
        next.delete("page");
        next.delete("status");
        setParams(next, { preventScrollReset: true });
    }
    return <>
        <MatchCalendar date={date} onChange={changeDate} />
        <FixtureExplorer matches={matches} refreshMatches={refreshMatches} date={date} showStatusFilters={!date}
            emptyMessage={date ? "No fixtures for this day. Choose another date or open All dates." : undefined} />
    </>;
}
