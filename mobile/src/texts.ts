import { ApiError } from "./api/client";
import {
    BuildFailure, Day, Grade, GroupPreference, LockedLesson, SetAsideReason, TimetableChange,
    Trade, Window, WishedDays,
} from "./api/types";
import { dateOf, minutesOf, timeOf } from "./time";

export const DAY_NAMES: Record<Day, string> = {
    MONDAY: "Δευτέρα",
    TUESDAY: "Τρίτη",
    WEDNESDAY: "Τετάρτη",
    THURSDAY: "Πέμπτη",
    FRIDAY: "Παρασκευή",
    SATURDAY: "Σάββατο",
    SUNDAY: "Κυριακή",
};

export const GRADE_NAMES: Record<Grade, string> = {
    GYM_A: "Α΄ Γυμνασίου",
    GYM_B: "Β΄ Γυμνασίου",
    GYM_C: "Γ΄ Γυμνασίου",
    LYK_A: "Α΄ Λυκείου",
    LYK_B: "Β΄ Λυκείου",
    LYK_C: "Γ΄ Λυκείου",
};

export const GROUP_NAMES: Record<GroupPreference, string> = {
    EITHER: "Δεν τον πειράζει",
    ALONE: "Μόνο ατομικό",
    GROUP: "Καλύτερα σε ομάδα",
};

/** "Τρίτη, Τετάρτη και Πέμπτη". */
function daysText(days: Day[]): string {
    const names = days.map((day) => DAY_NAMES[day]);
    const last = names[names.length - 1] ?? "";
    return names.length < 2 ? last : `${names.slice(0, -1).join(", ")} και ${last}`;
}

/** A wish about a region: "Κυψέλη: μόνο Τρίτη και Πέμπτη", or "Κυψέλη: όχι Παρασκευή". */
export function regionWishText(region: string, rule: WishedDays, days: Day[]): string {
    return `${region}: ${rule === "ONLY_ON" ? "μόνο" : "όχι"} ${daysText(days)}`;
}

/** The most lessons of a day: "2 μαθήματα", or none at all. */
export function mostText(atMost: number): string {
    return atMost === 0 ? "κανένα μάθημα" : lessonsText(atMost);
}

/** A wish about a day: "Παρασκευή: το πολύ 2 μαθήματα", or "Παρασκευή: κανένα μάθημα". */
export function dayWishText(day: Day, atMost: number): string {
    return `${DAY_NAMES[day]}: ${atMost === 0 ? "" : "το πολύ "}${mostText(atMost)}`;
}

/** "Τρίτη 16:00–20:00". */
export function windowText(window: Window): string {
    return `${DAY_NAMES[window.day]} ${timeOf(minutesOf(window.start))}–`
        + timeOf(minutesOf(window.end));
}

/** "Τρίτη 16:00–17:00 · Αρχαία": a lesson, wherever its day is not a heading. */
export function slotText(lesson: Window & { subject: string }): string {
    return `${windowText(lesson)} · ${lesson.subject}`;
}

/** "Τρίτη 8/9, 16:00–17:00": a time in the week of this Monday. */
export function datedSlotText(weekStart: string, { day, start, end }: Window): string {
    return `${DAY_NAMES[day]} ${dateOf(weekStart, day)}, ${timeOf(minutesOf(start))}–`
        + timeOf(minutesOf(end));
}

/** "εβδομάδα 7/9 – 13/9", inside a sentence. */
export function weekDates(weekStart: string): string {
    return `εβδομάδα ${dateOf(weekStart, "MONDAY")} – ${dateOf(weekStart, "SUNDAY")}`;
}

/** The title of a week: "Αυτή η εβδομάδα 7/9 – 13/9", or "Η εβδομάδα 14/9 – 20/9". */
export function weekText(weekStart: string, thisWeek: string): string {
    return `${weekStart === thisWeek ? "Αυτή η" : "Η"} ${weekDates(weekStart)}`;
}

/** The same with the students, such as "Τρίτη 16:00–17:00 · Αρχαία · Άννα, Νίκος". */
export function lockText(lock: LockedLesson): string {
    return `${slotText(lock)} · ${lock.students.join(", ")}`;
}

const INVALID = "Κάτι δεν πάει καλά εδώ. Έλεγξέ το.";

/** One for each ProblemCode of the server, as the teacher would read it. */
const PROBLEMS: Record<string, string> = {
    REQUIRED: "Συμπλήρωσέ το.",
    OUT_OF_RANGE: "Ο αριθμός είναι εκτός ορίων.",
    TOO_LONG: "Είναι πάρα πολλά.",
    INVALID_EMAIL: "Αυτό δεν μοιάζει με email. Έλεγξέ το.",
    INVALID,
    END_NOT_AFTER_START: "Το τέλος πρέπει να είναι μετά την αρχή.",
    NOT_ON_QUARTER_HOUR: "Διάλεξε ώρα ανά τέταρτο.",
    OVERLAPPING: "Πέφτει πάνω σε άλλη ώρα της ίδιας λίστας.",
    MAKEUP_OVERLAPS_WORK: "Πέφτει πάνω στις ώρες που κάνεις ιδιαίτερα.",
    MAKEUP_OVERLAPS_BLOCKED: "Πέφτει πάνω στις ώρες του φροντιστηρίου.",
    DUPLICATE: "Υπάρχει ήδη.",
    NOT_CONSECUTIVE_FROM_ONE: "Οι ομάδες πρέπει να ξεκινούν από 1 άτομο, χωρίς κενά.",
    CANNOT_CHANGE: "Αυτό δεν αλλάζει.",
    UNKNOWN_REGION: "Διάλεξε περιοχή από τη λίστα.",
    UNKNOWN_SUBJECT: "Αυτό το μάθημα δεν υπάρχει πια.",
    SAME_REGION: "Οι δύο περιοχές είναι ίδιες.",
    OUTSIDE_OFFERED_HOURS: "Είναι έξω από τις ώρες που κάνεις ιδιαίτερα.",
    OUTSIDE_SPARE_HOURS: "Είναι έξω από τις ώρες σου για αναπληρώσεις.",
    SHORTER_THAN_LESSON: "Δεν χωρά ούτε ένα μάθημα.",
    ALREADY_BEGUN: "Αυτό το μάθημα έχει ήδη ξεκινήσει.",
    ALREADY_CANCELLED: "Αυτό το μάθημα έχει ήδη ακυρωθεί.",
};

/** The same codes, where the general words would not help; by list or by field. */
const PROBLEMS_OF_FIELDS: Record<string, string> = {
    "email DUPLICATE": "Άλλος μαθητής σου έχει ήδη αυτό το email.",
    "email TOO_LONG": "Το email είναι πολύ μεγάλο.",
    "fullName TOO_LONG": "Το όνομα είναι πολύ μεγάλο.",
    "name TOO_LONG": "Το όνομα είναι πολύ μεγάλο.",
    "enrollments REQUIRED": "Διάλεξε τουλάχιστον ένα μάθημα.",
    "enrollments TOO_LONG": "Έως 5 μαθήματα.",
    "preferences REQUIRED": "Βάλε τουλάχιστον μία ώρα.",
    "preferences TOO_LONG": "Έως 10 ώρες.",
    "makeup TOO_LONG": "Έως 10 ώρες.",
    "durations REQUIRED": "Βάλε τουλάχιστον τη διάρκεια του ατομικού.",
    "subjects TOO_LONG": "Έφτασες τα 30 μαθήματα, που είναι το όριο. Σβήσε όσα δεν κάνεις πια.",
    "name DUPLICATE": "Υπάρχει ήδη μάθημα με αυτό το όνομα.",
};

/** What a problem of the server means, for the field it came with. */
export function problemText(field: string, code: string): string {
    const list = field.replace(/\[\d+\].*$/, "");
    return PROBLEMS_OF_FIELDS[`${field} ${code}`] ?? PROBLEMS_OF_FIELDS[`${list} ${code}`]
        ?? PROBLEMS[code] ?? INVALID;
}

/** How long to wait, in words, from seconds. */
export function waitText(seconds: number): string {
    if (seconds <= 60) {
        return "σε ένα λεπτό";
    }
    const minutes = Math.ceil(seconds / 60);
    if (minutes < 60) {
        return `σε ${minutes} λεπτά`;
    }
    const hours = Math.ceil(minutes / 60);
    return hours === 1 ? "σε μία ώρα" : `σε ${hours} ώρες`;
}

/** What to tell the teacher about a failed request, when no screen knows better. */
export function failureText(error: unknown): string {
    if (!(error instanceof ApiError)) {
        return "Κάτι πήγε στραβά στην εφαρμογή. Κλείσ' την και άνοιξέ την ξανά.";
    }
    if (error.status === 0) {
        return "Δεν υπάρχει σύνδεση με τον server. Έλεγξε το internet σου και δοκίμασε ξανά.";
    }
    if (error.status === 429) {
        return `Έγιναν πολλές προσπάθειες. Δοκίμασε ξανά ${waitText(error.retryAfter)}.`;
    }
    if (error.signedOut) {
        return "Η σύνδεσή σου έληξε. Συνδέσου ξανά.";
    }
    if (error.status === 404) {
        return "Αυτό δεν υπάρχει πια. Γύρνα πίσω και ξαναδοκίμασε.";
    }
    if (error.body.code === "FORM_FULL") {
        return "Έφτασες τους 100 μαθητές, που είναι το όριο. Σβήσε όσους δεν κάνουν πια μάθημα.";
    }
    if (error.body.code === "CHANGED_MEANWHILE") {
        return "Κάτι άλλαξε την ίδια στιγμή. Δοκίμασε ξανά.";
    }
    if (error.status === 400) {
        return "Κάτι δεν πάει καλά στα στοιχεία. Έλεγξέ τα.";
    }
    return "Κάτι πήγε στραβά από τη δική μας πλευρά. Δοκίμασε ξανά σε λίγο.";
}

/** Why a build ended without finishing, and what the teacher can do. */
export const BUILD_FAILURES: Record<BuildFailure, string> = {
    NOT_READY: "Λείπουν στοιχεία για το πρόγραμμα. Η οθόνη «Πρόγραμμα» λέει τι λείπει.",
    NOTHING_FOUND: "Δεν βρέθηκε πρόγραμμα στον χρόνο που έχει ο υπολογισμός. Αν αλλάξεις "
        + "κάτι, όπως ώρες ή μαθητές, φτιάξ' το ξανά.",
    TOO_MANY_OPTIONS: "Οι μαθητές και οι ώρες τους είναι πάρα πολλοί για ένα πρόγραμμα. Δες "
        + "στους μαθητές αν υπάρχουν κάποιοι που δεν γνωρίζεις, και σβήσ' τους.",
    CHANGED_MEANWHILE: "Άλλαξαν στοιχεία όσο φτιαχνόταν το πρόγραμμα. Φτιάξ' το ξανά, για να "
        + "τα λάβει υπόψη.",
    NO_BUILD: "Δεν υπάρχει πρόγραμμα ακόμα. Φτιάξε πρώτα ένα.",
    SERVER_ERROR: "Κάτι πήγε στραβά από τη δική μας πλευρά. Δοκίμασε ξανά σε λίγο.",
};

/** When the timetable the teacher acted on was replaced or changed; it is read again. */
export const CHOICES_CHANGED_TEXT = "Οι επιλογές άλλαξαν στο μεταξύ. Δες τις όπως είναι τώρα και "
    + "διάλεξε ξανά.";

/**
 * Why a build did not keep a lesson as the teacher asked.
 *
 * @param newer the newer lock that won, if the server named one and it is known
 */
export function setAsideText(reason: SetAsideReason, newer?: LockedLesson): string {
    const other = newer === undefined ? "άλλο μάθημα που κράτησες μετά"
        : `το μάθημα «${slotText(newer)}», που κράτησες μετά`;
    switch (reason) {
        case "NO_LONGER_FITS":
            return "Δεν ταιριάζει πια με τα στοιχεία των μαθητών, τις ώρες σου ή τη διάρκεια των "
                + "μαθημάτων.";
        case "FORBIDDEN":
            return "Έχεις ζητήσει και «Όχι αυτή την ώρα».";
        case "NO_TIME_TO_TRAVEL_TO_SCHOOL":
            return "Δεν προλαβαίνεις τη διαδρομή από ή προς το φροντιστήριο.";
        case "OVERLAP":
            return `Πέφτει στην ίδια ώρα με ${other}.`;
        case "SAME_SUBJECT_SAME_DAY":
            return `Ένας μαθητής θα έκανε δύο φορές το ίδιο μάθημα την ίδια μέρα, με ${other}.`;
        case "MORE_THAN_LESSONS_PER_WEEK":
            return "Με όσα κράτησες μετά, ένας μαθητής θα είχε παραπάνω μαθήματα από όσα κάνει την "
                + "εβδομάδα.";
        case "NO_TIME_TO_TRAVEL":
            return `Δεν προλαβαίνεις τη διαδρομή από ή προς ${other}.`;
    }
}

/** "1 μάθημα", "2 μαθήματα". */
export function lessonsText(count: number): string {
    return count === 1 ? "1 μάθημα" : `${count} μαθήματα`;
}

/** "1 μαθητή", "2 μαθητές": as the object of a sentence. */
function studentsText(count: number): string {
    return count === 1 ? "1 μαθητή" : `${count} μαθητές`;
}

/** "1 μάθημα" or "2 μαθήματα" more or fewer alone than the best; nothing if the same. */
function aloneText(count: number): string | undefined {
    if (count === 0) {
        return undefined;
    }
    const size = Math.abs(count);
    const fewer = size === 1 ? "λιγότερο" : "λιγότερα";
    const word = count > 0 ? "παραπάνω" : fewer;
    return `${lessonsText(size)} ${word} χωρίς ομάδα`;
}

/** No number: one lesson may break two wishes, and the notice of the timetable names them. */
function wishesText(broken: number): string | undefined {
    if (broken === 0) {
        return undefined;
    }
    return `τηρεί ${broken > 0 ? "λιγότερο" : "περισσότερο"} τις προτιμήσεις σου`;
}

/**
 * Better or worse times for the students. No number: a step of a student of the last school
 * year (Γ΄ Λυκείου) counts three times, so the server's count is not one per student.
 */
function preferenceText(steps: number): string | undefined {
    if (steps === 0) {
        return undefined;
    }
    return `${steps > 0 ? "χειρότερες" : "καλύτερες"} ώρες για κάποιους μαθητές`;
}

function travelText(minutes: number): string | undefined {
    if (minutes === 0) {
        return undefined;
    }
    const size = Math.abs(minutes);
    return `${size} ${size === 1 ? "λεπτό" : "λεπτά"} ${minutes > 0 ? "περισσότερη" : "λιγότερη"} `
        + "μετακίνηση";
}

/**
 * What an alternative costs next to the best, in the order of the engine's weights, to follow
 * a colon, such as "1 μάθημα παραπάνω χωρίς ομάδα, 30 λεπτά λιγότερη μετακίνηση". A negative
 * part is a gain.
 */
export function tradeText(pays: Trade): string {
    const parts = [aloneText(pays.lessonsAlone), wishesText(pays.brokenWishes),
        preferenceText(pays.preferenceSteps), travelText(pays.travelMinutes)]
        .filter((part): part is string => part !== undefined);
    return parts.length === 0 ? "ίδιο κόστος, σε άλλες ώρες." : `${parts.join(", ")}.`;
}

/** How today's data differs from the timetable's, one sentence per reason. */
export function changeText(change: TimetableChange): string {
    const lessons = change.lessonIds.length;
    const students = change.studentIds.length;
    switch (change.reason) {
        case "STUDENTS_CHANGED":
            return students === 1
                ? "1 μαθητής προστέθηκε ή άλλαξε τα στοιχεία του μετά το πρόγραμμα."
                : `${students} μαθητές προστέθηκαν ή άλλαξαν τα στοιχεία τους μετά το πρόγραμμα.`;
        case "DURATION_CHANGED":
            return `${lessonsText(lessons)} ${lessons === 1 ? "έχει" : "έχουν"} άλλη διάρκεια `
                + "από αυτή που ορίζεις τώρα.";
        case "OUTSIDE_WORK_HOURS":
            return `${lessonsText(lessons)} είναι πια έξω από τις ώρες σου.`;
        case "SCHOOL_OVER_LESSON":
            return `Το φροντιστήριο πέφτει πάνω σε ${lessonsText(lessons)}.`;
        case "MAKEUP_HOURS_CHANGED":
            return `Οι ώρες αναπλήρωσης για ${studentsText(students)} δεν ταιριάζουν πια με τις `
                + "δικές σου.";
        case "WISHES_CHANGED":
            return "Άλλαξαν οι προτιμήσεις σου μετά το πρόγραμμα.";
    }
}
