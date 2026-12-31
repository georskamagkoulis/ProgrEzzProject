import { Href } from "expo-router";

import { Readiness } from "./api/types";
import { problemText, windowText } from "./texts";

/** One thing the timetable still needs, and the screen that fixes it. */
interface Missing {
    text: string;
    href: Href;
}

/** What the readiness report says, in the teacher's words, each with where to fix it. */
export function missingItems(report: Readiness): Missing[] {
    const items: Missing[] = [];
    // First: the hours of a school, and every student, need a region to choose.
    if (report.regionsMissing) {
        items.push({ text: "Δεν έχεις βάλει τις περιοχές που κάνεις μαθήματα.", href: "/regions" });
    }
    if (report.weekMissing) {
        items.push({ text: "Δεν έχεις βάλει τις ώρες που κάνεις ιδιαίτερα.", href: "/week" });
    }
    if (report.schoolRegionMissing) {
        items.push({ text: "Λείπει η περιοχή του φροντιστηρίου.", href: "/week" });
    }
    if (report.durationsMissing) {
        items.push({ text: "Δεν έχεις βάλει πόσο κρατά ένα μάθημα.", href: "/durations" });
    }
    const trips = report.missingTravelTimes;
    const firstTrip = trips[0];
    if (firstTrip !== undefined) {
        items.push({
            text: trips.length === 1
                ? `Λείπει ο χρόνος από ${firstTrip.region} έως ${firstTrip.otherRegion}.`
                : `Λείπουν ${trips.length} χρόνοι μετακίνησης, όπως από ${firstTrip.region} `
                    + `έως ${firstTrip.otherRegion}.`,
            href: "/travel",
        });
    }
    for (const issue of report.preferences) {
        items.push({
            text: `${issue.fullName}: η ${issue.priority}η ώρα (${windowText(issue.window)}). `
                + problemText("preferences", issue.reason),
            href: { pathname: "/students/[id]", params: { id: String(issue.studentId) } },
        });
    }
    return items;
}
