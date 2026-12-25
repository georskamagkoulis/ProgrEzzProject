import { ApiError } from "../src/api/client";
import { changeText, failureText, tradeText, waitText } from "../src/texts";

describe("waitText", () => {
    it("says minutes and hours, never thousands of minutes", () => {
        expect(waitText(30)).toBe("σε ένα λεπτό");
        expect(waitText(600)).toBe("σε 10 λεπτά");
        expect(waitText(3600)).toBe("σε μία ώρα");
        expect(waitText(86401)).toBe("σε 25 ώρες");
    });
});

describe("failureText", () => {
    it("tells a missing connection from a fault of the server", () => {
        expect(failureText(new ApiError(0))).toContain("internet");
        expect(failureText(new ApiError(500))).toContain("δική μας πλευρά");
        expect(failureText(new TypeError())).toContain("εφαρμογή");
    });

    it("says that there is no room for another student", () => {
        expect(failureText(new ApiError(409, { code: "FORM_FULL" }))).toContain("100 μαθητές");
    });
});

describe("tradeText", () => {
    it("says each cost in the order of the weights, more or less", () => {
        expect(tradeText({ lessonsAlone: 1, preferenceSteps: 0, travelMinutes: -30 }))
            .toBe("1 μάθημα παραπάνω χωρίς ομάδα, 30 λεπτά λιγότερη μετακίνηση.");
        expect(tradeText({ lessonsAlone: -2, preferenceSteps: 3, travelMinutes: 0 }))
            .toBe("2 μαθήματα λιγότερα χωρίς ομάδα, χειρότερες ώρες για κάποιους μαθητές.");
    });

    it("says when an alternative costs the same", () => {
        expect(tradeText({ lessonsAlone: 0, preferenceSteps: 0, travelMinutes: 0 }))
            .toBe("ίδιο κόστος, σε άλλες ώρες.");
    });
});

describe("changeText", () => {
    it("has a sentence for every reason, by count", () => {
        expect(changeText({ reason: "STUDENTS_CHANGED", lessonIds: [1], studentIds: [4] }))
            .toBe("1 μαθητής προστέθηκε ή άλλαξε τα στοιχεία του μετά το πρόγραμμα.");
        expect(changeText({ reason: "DURATION_CHANGED", lessonIds: [1, 2], studentIds: [] }))
            .toBe("2 μαθήματα έχουν άλλη διάρκεια από αυτή που ορίζεις τώρα.");
        expect(changeText({ reason: "OUTSIDE_WORK_HOURS", lessonIds: [1], studentIds: [] }))
            .toBe("1 μάθημα είναι πια έξω από τις ώρες σου.");
        expect(changeText({ reason: "MAKEUP_HOURS_CHANGED", lessonIds: [], studentIds: [4] }))
            .toBe("Οι ώρες αναπλήρωσης για 1 μαθητή δεν ταιριάζουν πια με τις δικές σου.");
    });
});
