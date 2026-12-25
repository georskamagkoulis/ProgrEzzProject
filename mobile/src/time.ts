import { Day, Window } from "./api/types";

/** The week in order, Monday first, as in Greece. */
export const DAYS: Day[] = [
    "MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY", "SUNDAY",
];

/** The last moment a window may end: the server's day ends at 23:45, not at midnight. */
export const LAST_MINUTE = 23 * 60 + 45;

/** Minutes after midnight from "HH:mm" or "HH:mm:ss". */
export function minutesOf(time: string): number {
    const [hours = "0", minutes = "0"] = time.split(":");
    return Number(hours) * 60 + Number(minutes);
}

/** "HH:mm" from minutes after midnight. */
export function timeOf(minutes: number): string {
    const hours = Math.floor(minutes / 60);
    return `${String(hours).padStart(2, "0")}:${String(minutes % 60).padStart(2, "0")}`;
}

/** The date some days after another, both "yyyy-MM-dd"; in UTC, so no clock change matters. */
export function datePlus(date: string, days: number): string {
    const moment = new Date(`${date}T00:00:00Z`);
    moment.setUTCDate(moment.getUTCDate() + days);
    return moment.toISOString().slice(0, 10);
}

/** "8/9": the date of a day in the week of this Monday, "yyyy-MM-dd". */
export function dateOf(weekStart: string, day: Day): string {
    const [, month, dayOfMonth] = datePlus(weekStart, DAYS.indexOf(day)).split("-");
    return `${Number(dayOfMonth)}/${Number(month)}`;
}

/** "στις 25/12, 12:05": a moment of the server, in the phone's time zone. */
export function momentText(moment: string): string {
    const local = new Date(moment);
    return `στις ${local.getDate()}/${local.getMonth() + 1}, `
        + timeOf(local.getHours() * 60 + local.getMinutes());
}

/** The window as the server accepts it, without seconds. */
export function shortWindow(window: Window): Window {
    return { day: window.day, start: timeOf(minutesOf(window.start)),
        end: timeOf(minutesOf(window.end)) };
}

/** Windows by day and start, as the teacher reads a week. */
export function inWeekOrder(windows: Window[]): Window[] {
    return [...windows].sort((a, b) => DAYS.indexOf(a.day) - DAYS.indexOf(b.day)
        || minutesOf(a.start) - minutesOf(b.start));
}
