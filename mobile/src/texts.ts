import { ApiError } from "./api/client";
import { BuildFailure, Day, Grade, GroupPreference, Window } from "./api/types";
import { minutesOf, timeOf } from "./time";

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

/** "Τρίτη 16:00–20:00". */
export function windowText(window: Window): string {
    return `${DAY_NAMES[window.day]} ${timeOf(minutesOf(window.start))}–`
        + timeOf(minutesOf(window.end));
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
    NOT_READY: "Λείπουν στοιχεία για το πρόγραμμα. Δες τι λείπει στην αρχική.",
    NOTHING_FOUND: "Δεν βρέθηκε πρόγραμμα στον χρόνο που έχει ο υπολογισμός. Αν αλλάξεις "
        + "κάτι, όπως ώρες ή μαθητές, φτιάξ' το ξανά.",
    CHANGED_MEANWHILE: "Άλλαξαν στοιχεία όσο φτιαχνόταν το πρόγραμμα. Φτιάξ' το ξανά, για να "
        + "τα λάβει υπόψη.",
    NO_BUILD: "Δεν υπάρχει πρόγραμμα ακόμα. Φτιάξε πρώτα ένα.",
    SERVER_ERROR: "Κάτι πήγε στραβά από τη δική μας πλευρά. Δοκίμασε ξανά σε λίγο.",
};

/** "1 μάθημα", "2 μαθήματα". */
export function lessonsText(count: number): string {
    return count === 1 ? "1 μάθημα" : `${count} μαθήματα`;
}
