/** Everything the page says that depends on the data or on the server's answer. */

export const DAYS = {
    MONDAY: "Δευτέρα",
    TUESDAY: "Τρίτη",
    WEDNESDAY: "Τετάρτη",
    THURSDAY: "Πέμπτη",
    FRIDAY: "Παρασκευή",
    SATURDAY: "Σάββατο",
    SUNDAY: "Κυριακή",
};

export const GRADES = {
    GYM_A: "Α΄ Γυμνασίου",
    GYM_B: "Β΄ Γυμνασίου",
    GYM_C: "Γ΄ Γυμνασίου",
    LYK_A: "Α΄ Λυκείου",
    LYK_B: "Β΄ Λυκείου",
    LYK_C: "Γ΄ Λυκείου",
};

export const GROUPS = {
    EITHER: "Δεν με πειράζει",
    ALONE: "Μόνο ατομικό",
    GROUP: "Καλύτερα σε ομάδα",
};

/** One for each ProblemCode of the server that a student can cause. */
const PROBLEMS = {
    REQUIRED: "Συμπλήρωσέ το.",
    OUT_OF_RANGE: "Διάλεξε από 1 έως 5.",
    TOO_LONG: "Είναι πάρα πολλά.",
    INVALID_EMAIL: "Αυτό δεν μοιάζει με email. Έλεγξέ το.",
    INVALID: "Κάτι δεν πάει καλά εδώ. Έλεγξέ το.",
    END_NOT_AFTER_START: "Το τέλος πρέπει να είναι μετά την αρχή.",
    NOT_ON_QUARTER_HOUR: "Διάλεξε ώρα ανά τέταρτο.",
    OVERLAPPING: "Πέφτει πάνω σε άλλη ώρα που έβαλες.",
    DUPLICATE: "Το έχεις ήδη βάλει.",
    CANNOT_CHANGE: "Αυτό το αλλάζει μόνο ο καθηγητής σου.",
    UNKNOWN_REGION: "Διάλεξε περιοχή από τη λίστα.",
    UNKNOWN_SUBJECT: "Αυτό το μάθημα δεν υπάρχει πια.",
    OUTSIDE_OFFERED_HOURS: "Ο καθηγητής σου δεν μπορεί πια αυτή την ώρα. Βγάλε την.",
    OUTSIDE_SPARE_HOURS: "Αυτή η ώρα δεν είναι πια διαθέσιμη. Βγάλε την.",
    SHORTER_THAN_LESSON: "Δεν φτάνει για ένα μάθημα. Βγάλε την και βάλε περισσότερη ώρα.",
};

/** The same codes, where the general words would not help. */
const PROBLEMS_OF_FIELDS = {
    "enrollments REQUIRED": "Διάλεξε τουλάχιστον ένα μάθημα.",
    "enrollments TOO_LONG": "Διάλεξε έως 5 μαθήματα.",
    "preferences REQUIRED": "Διάλεξε τουλάχιστον μία ώρα και πάτα «Πρόσθεσε αυτή την ώρα».",
    "preferences TOO_LONG": "Βάλε έως 10 ώρες.",
    "makeup TOO_LONG": "Βάλε έως 10 ώρες.",
    "confirmed REQUIRED": "Για να σταλεί, χρειάζεται να το τσεκάρεις.",
};

export function problemText(field, code) {
    return PROBLEMS_OF_FIELDS[`${field} ${code}`] ?? PROBLEMS[code] ?? PROBLEMS.INVALID;
}

/** What to tell the student about a failed request; retryAfter is in seconds, 0 if unknown. A
 * personal link is replaced by each newer email. */
export function failureText(status, code, retryAfter, personal) {
    if (status === 404 && personal) {
        return "Αυτό το link δεν ισχύει πια. Δες αν σου ήρθε νεότερο email με άλλο link. Αλλιώς, "
            + "ζήτα νέο από τον καθηγητή σου.";
    }
    if (status === 404) {
        return "Αυτό το link δεν ισχύει πια. Ζήτα νέο από τον καθηγητή σου.";
    }
    if (code === "FORM_BUSY") {
        return "Η φόρμα δέχτηκε πολλές απαντήσεις μαζεμένες, και η δική σου δεν στάλθηκε ακόμα. "
            + "Ό,τι έγραψες είναι εδώ: άσε τη σελίδα ανοιχτή και ξαναπάτα το κουμπί "
            + `${wait(retryAfter)}.`;
    }
    if (status === 429) {
        return "Έγιναν πολλές προσπάθειες από τη σύνδεσή σου. Δοκίμασε ξανά "
            + `${wait(retryAfter)}.`;
    }
    if (code === "FORM_FULL") {
        return "Η φόρμα δεν δέχεται άλλους μαθητές. Μίλα με τον καθηγητή σου.";
    }
    if (status === 0) {
        return "Δεν υπάρχει σύνδεση με τη σελίδα. Έλεγξε το internet σου και δοκίμασε ξανά.";
    }
    return "Κάτι πήγε στραβά από τη δική μας πλευρά. Δοκίμασε ξανά σε λίγο.";
}

function wait(seconds) {
    const minutes = Math.ceil(seconds / 60);
    if (!minutes) {
        return "αργότερα";
    }
    return minutes === 1 ? "σε 1 λεπτό" : `σε ${minutes} λεπτά`;
}
