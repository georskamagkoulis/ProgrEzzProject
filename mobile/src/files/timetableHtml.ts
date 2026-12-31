import { Day, LessonChange, TeachingWeek, Timetable, TimetableLesson } from "../api/types";
import { DAY_NAMES, weekDates, windowText } from "../texts";
import { dateOf, DAYS, minutesOf, timeOf } from "../time";

/** A lesson on the page, with what is unusual about it, if anything. */
interface Entry {
    lesson: TimetableLesson;
    note?: string;
    /** It does not take place: struck out, at its usual time. */
    off?: boolean;
}

/** A4 sideways, in the units of the printer: 72 to the inch. */
export const PAGE = { width: 842, height: 595 };

/** Text as it is, also when a student's name holds HTML: anyone with the form can write one. */
function safe(text: string): string {
    return text.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;").replace(/'/g, "&#39;");
}

function entryHtml({ lesson, note, off = false }: Entry): string {
    const students = lesson.students.map((seat) => seat.fullName).join(", ");
    return `<div class="lesson${off ? " off" : ""}">`
        + `<b>${timeOf(minutesOf(lesson.start))}–${timeOf(minutesOf(lesson.end))}</b>`
        + `<div>${safe(lesson.subject)}</div>`
        + `<div class="who">${safe(students)}</div>`
        + `<div>Σπίτι: ${safe(lesson.host)}, ${safe(lesson.region)}</div>`
        + (note === undefined ? "" : `<div class="note">${safe(note)}</div>`)
        + "</div>";
}

/** Smaller letters for a fuller day, so that a usual week stays on one page. */
function letters(mostInADay: number): number {
    return mostInADay <= 5 ? 11 : mostInADay <= 7 ? 9 : 7.5;
}

/** One page: a column for each day that has lessons, each day in order of time. */
function page(title: string, entries: Entry[], dayTitle: (day: Day) => string): string {
    const columns = DAYS
        .map((day) => ({ day, ofDay: entries
            .filter(({ lesson }) => lesson.day === day)
            .sort((a, b) => minutesOf(a.lesson.start) - minutesOf(b.lesson.start)) }))
        .filter(({ ofDay }) => ofDay.length > 0);
    const size = letters(Math.max(0, ...columns.map(({ ofDay }) => ofDay.length)));
    return `<!DOCTYPE html><html lang="el"><head><meta charset="utf-8"><style>
@page { size: ${PAGE.width}pt ${PAGE.height}pt; margin: 0; }
* { box-sizing: border-box; }
body { margin: 0; padding: 24px; font-family: sans-serif; font-size: ${size}px; color: #1b2440; }
h1 { margin: 0 0 12px; font-size: 18px; }
.week { display: flex; gap: 6px; align-items: flex-start; }
.day { flex: 1 1 0; min-width: 0; }
h2 { margin: 0 0 6px; padding: 4px; font-size: ${size + 1}px; background: #1b2440; color: #fff;
  text-align: center; -webkit-print-color-adjust: exact; }
.lesson { margin-bottom: 6px; padding: 5px; border: 1px solid #9aa1b5; line-height: 1.3;
  overflow-wrap: anywhere; break-inside: avoid; }
.who { font-weight: bold; }
.note { font-style: italic; }
.off > :not(.note) { text-decoration: line-through; }
</style></head><body><h1>${safe(title)}</h1><div class="week">`
        + columns.map(({ day, ofDay }) => `<div class="day"><h2>${safe(dayTitle(day))}</h2>`
            + ofDay.map(entryHtml).join("") + "</div>").join("")
        + "</div></body></html>";
}

/** The lessons of every week, for a PDF. */
export function timetableHtml(timetable: Timetable): string {
    return page("Το εβδομαδιαίο πρόγραμμά μου", timetable.lessons.map((lesson) => ({ lesson })),
        (day) => DAY_NAMES[day]);
}

/** One week with its dates, for a PDF: what changed says so, and what is off is struck out. */
export function weekHtml(week: TeachingWeek): string {
    const notes = new Map<number, string>();
    const usual = ({ lesson }: LessonChange) => `(κανονικά ${windowText(lesson)})`;
    week.moves.forEach((move) => notes.set(move.lesson.id, `Άλλαξε ώρα ${usual(move)}`));
    week.makeUps.forEach((makeUp) => notes.set(makeUp.lesson.id, `Αναπλήρωση ${usual(makeUp)}`));
    return page(`Το πρόγραμμά μου, ${weekDates(week.weekStart)}`, [
        ...week.lessons.map((lesson) => ({ lesson, note: notes.get(lesson.id) })),
        ...week.notHeld.map((lesson) => ({ lesson, note: "Δεν γίνεται", off: true })),
    ], (day) => `${DAY_NAMES[day]} ${dateOf(week.weekStart, day)}`);
}
