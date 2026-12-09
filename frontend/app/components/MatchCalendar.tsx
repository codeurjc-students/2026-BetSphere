import { calendarLabel, moveDate, todayDate } from "../services/match-calendar";

export default function MatchCalendar({ date, onChange, busy = false }: { date: string | null; onChange: (date: string | null) => void; busy?: boolean }) {
    const today = todayDate();
    const anchor = date ?? today;
    const days = Array.from({ length: 7 }, (_, index) => moveDate(anchor, index - 1));
    const month = new Intl.DateTimeFormat("en-GB", { month: "long", year: "numeric", timeZone: "UTC" }).format(new Date(anchor + "T12:00:00Z"));
    return <section className="match-calendar" aria-label="Match calendar" aria-busy={busy}>
        <div className="calendar-heading">
            <p className="muted mb-0">{date ? month : "All dates"}</p>
            <div className="calendar-actions">
                <button className="btn btn-outline-light" type="button" aria-pressed={date === null} onClick={() => onChange(null)}>All dates</button>
                <label className="calendar-jump">Jump to date<input aria-label="Jump to date" className="form-control" type="date" min="0001-01-02" max="9999-12-25" value={date ?? ""} onChange={event => { if (event.target.value) onChange(event.target.value); }} /></label>
            </div>
        </div>
        <div className="calendar-days">
            <button type="button" className="calendar-arrow" aria-label="Previous day" onClick={() => onChange(moveDate(anchor, -1))}>‹</button>
            <div className="calendar-strip" aria-label="Choose match day">
                {days.map(day => <button type="button" key={day} aria-pressed={day === date} aria-label={day} className="calendar-day" onClick={() => onChange(day)}>
                    <span>{calendarLabel(day, today)}</span><time dateTime={day}>{new Intl.DateTimeFormat("en-GB", { day: "numeric", month: "short", timeZone: "UTC" }).format(new Date(day + "T12:00:00Z"))}</time>
                </button>)}
            </div>
            <button type="button" className="calendar-arrow" aria-label="Next day" onClick={() => onChange(moveDate(anchor, 1))}>›</button>
        </div>
        {!date && <p className="muted small mt-3 mb-0">Browse the full schedule using the status filters, or choose a day above.</p>}
    </section>;
}
