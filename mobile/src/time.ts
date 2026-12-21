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
