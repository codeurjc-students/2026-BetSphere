/** Calendar dates are strings, never UTC conversions of a local midnight. */
export function todayDate(now = new Date()): string {
    return [String(now.getFullYear()).padStart(4, "0"), String(now.getMonth() + 1).padStart(2, "0"), String(now.getDate()).padStart(2, "0")].join("-");
}
export function validCalendarDate(value: string): boolean {
    if (!/^\d{4}-\d{2}-\d{2}$/.test(value) || value.startsWith("0000")) return false;
    const parsed = new Date(value + "T12:00:00Z");
    return Number.isFinite(parsed.getTime()) && parsed.toISOString().slice(0, 10) === value;
}
export function moveDate(value: string, days: number): string {
    const date = new Date(value + "T12:00:00Z");
    date.setUTCDate(date.getUTCDate() + days);
    return date.toISOString().slice(0, 10);
}
export function calendarLabel(value: string, today: string): string {
    if (value === today) return "Today";
    if (value === moveDate(today, -1)) return "Yesterday";
    if (value === moveDate(today, 1)) return "Tomorrow";
    return new Intl.DateTimeFormat("en-GB", { weekday: "short", day: "numeric", timeZone: "UTC" }).format(new Date(value + "T12:00:00Z"));
}

export function selectedCalendarDate(params: URLSearchParams): string | null {
    const raw = params.get("date");
    if (raw === "all" || (!raw && params.get("view") === "all")) return null;
    if (raw && !validCalendarDate(raw)) throw new Response("Invalid match date", { status: 400 });
    return raw || todayDate();
}
