import { Day, TeachingWeek, Timetable, TimetableLesson } from "../src/api/types";
import { timetableHtml, weekHtml } from "../src/files/timetableHtml";

function lesson(id: number, day: Day, start: string, ...students: string[]): TimetableLesson {
    return { id, day, start: `${start}:00`, end: "21:00:00", subject: "Αρχαία",
        host: students[0] ?? "", region: "Γαλάτσι", students: students.map((fullName, index) =>
            ({ studentId: index, fullName, preferenceRank: 1 })) };
}

function timetable(...lessons: TimetableLesson[]): Timetable {
    return { id: 7, lessons, gaps: [], provenBest: true, needsRebuild: false, changes: [],
        wishesNotKept: { regions: [], days: [] } };
}

/** The text of the page in reading order, without the tags. */
function words(html: string): string {
    return html.replace(/<style>.*<\/style>/s, "").replace(/<[^>]+>/g, " ")
        .replace(/\s+/g, " ").trim();
}

describe("timetableHtml", () => {
    it("has a column for each day with lessons, in order of time", () => {
        const html = timetableHtml(timetable(lesson(1, "FRIDAY", "18:00", "Ζωή"),
            lesson(2, "TUESDAY", "19:00", "Άννα", "Νίκος"), lesson(3, "TUESDAY", "16:00", "Μάνος")));

        expect(words(html)).toBe("Το εβδομαδιαίο πρόγραμμά μου "
            + "Τρίτη 16:00–21:00 Αρχαία Μάνος Σπίτι: Μάνος, Γαλάτσι "
            + "19:00–21:00 Αρχαία Άννα, Νίκος Σπίτι: Άννα, Γαλάτσι "
            + "Παρασκευή 18:00–21:00 Αρχαία Ζωή Σπίτι: Ζωή, Γαλάτσι");
    });

    it("shows a name that holds HTML as it was typed", () => {
        const html = timetableHtml(timetable(
            lesson(1, "MONDAY", "16:00", "<img src=\"https://example.com/x\">&")));

        expect(html).not.toContain("<img");
        expect(html).toContain("&lt;img src=&quot;https://example.com/x&quot;&gt;&amp;");
    });
});

describe("weekHtml", () => {
    it("has dates, and says what changed and what does not take place", () => {
        const usual = lesson(1, "TUESDAY", "16:00", "Άννα");
        const madeUp = lesson(1, "FRIDAY", "10:00", "Άννα");
        const week: TeachingWeek = {
            weekStart: "2026-09-07", lessons: [madeUp],
            makeUps: [{ lesson: usual, day: "FRIDAY", start: "10:00:00", end: "21:00:00" }],
            moves: [], notHeld: [lesson(2, "MONDAY", "17:00", "Ζωή")],
            cancellationsLeft: 0, begunLessonIds: [], canUndo: true,
        };

        expect(words(weekHtml(week))).toBe("Το πρόγραμμά μου, εβδομάδα 7/9 – 13/9 "
            + "Δευτέρα 7/9 17:00–21:00 Αρχαία Ζωή Σπίτι: Ζωή, Γαλάτσι Δεν γίνεται "
            + "Παρασκευή 11/9 10:00–21:00 Αρχαία Άννα Σπίτι: Άννα, Γαλάτσι "
            + "Αναπλήρωση (κανονικά Τρίτη 16:00–21:00)");
    });
});
