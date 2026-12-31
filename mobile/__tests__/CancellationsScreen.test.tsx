import { Alert } from "react-native";
import { act, fireEvent, screen } from "@testing-library/react-native";

import { RearrangedWeek, TeachingWeek, TimetableLesson } from "../src/api/types";
import { today } from "../src/clock";
import CancellationsScreen from "../src/screens/CancellationsScreen";
import { weekText } from "../src/texts";
import { dateOf, datePlus } from "../src/time";
import { answer, bodiesSentTo, serverRoutes } from "../testing/fakeFetch";
import { router } from "../testing/router";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/clock", () => ({ today: jest.fn(() => "MONDAY") }));
jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

const CURRENT = "GET /api/weeks/current";
const PROPOSE = "POST /api/weeks/proposals";
const CONFIRM = "POST /api/weeks/changes";
const UNDO = "DELETE /api/weeks/2026-09-07/changes";

const ANNA: TimetableLesson = {
    id: 3, day: "TUESDAY", start: "16:00:00", end: "17:00:00", subject: "Αρχαία", host: "Άννα",
    region: "Γαλάτσι", students: [{ studentId: 1, fullName: "Άννα", preferenceRank: 1 }],
};
const GROUP: TimetableLesson = {
    id: 4, day: "THURSDAY", start: "17:00:00", end: "18:30:00", subject: "Φυσική",
    host: "Νίκος", region: "Γαλάτσι",
    students: [{ studentId: 2, fullName: "Νίκος", preferenceRank: 1 },
        { studentId: 5, fullName: "Ζωή", preferenceRank: 1 }],
};
const FRIDAY = { day: "FRIDAY" as const, start: "10:00:00", end: "11:00:00" };
const WEEK: TeachingWeek = {
    weekStart: "2026-09-07", lessons: [ANNA, GROUP], makeUps: [], moves: [], notHeld: [],
    cancellationsLeft: 2, begunLessonIds: [], canUndo: false,
};
const BEFORE = [ANNA, GROUP].map(({ id, day, start, end }) => ({ lessonId: id, day, start, end }));
const PROPOSED: RearrangedWeek = {
    weekStart: "2026-09-07", before: BEFORE, lessons: [GROUP, { ...ANNA, ...FRIDAY }],
    makeUps: [{ lesson: ANNA, ...FRIDAY }], moves: [], noMakeUp: [], provenBest: true,
};
const CHANGED: TeachingWeek = {
    ...WEEK, lessons: PROPOSED.lessons, makeUps: PROPOSED.makeUps, cancellationsLeft: 1,
    canUndo: true,
};

const CANCEL_ANNA = { name: "Ακύρωση: Τρίτη 8/9, 16:00–17:00 · Αρχαία · Άννα" };
const THURSDAY = { name: "Πέμπτη, 1 μάθημα" };
const CANCEL_GROUP = { name: "Ακύρωση: Πέμπτη 10/9, 17:00–18:30 · Φυσική · Νίκος, Ζωή" };

/** Presses a button of the dialog that Alert.alert showed last. */
async function answerTheDialog(text: string) {
    const buttons = jest.mocked(Alert.alert).mock.calls.at(-1)?.[2] ?? [];
    await act(async () => {
        buttons.find((button) => button.text === text)?.onPress?.();
    });
}

/** Opens the screen and asks to cancel Άννα's lesson. */
async function cancelAnna(how: string) {
    await renderSignedIn(<CancellationsScreen />);
    await fireEvent.press(await screen.findByRole("button", CANCEL_ANNA));
    await answerTheDialog(how);
}

beforeEach(() => {
    jest.spyOn(Alert, "alert").mockReset().mockImplementation(() => undefined);
    router.push.mockClear();
});

describe("dates of a week", () => {
    it("cross the end of a month and of a year", () => {
        expect(dateOf("2026-12-28", "SUNDAY")).toBe("3/1");
        expect(datePlus("2026-12-28", 7)).toBe("2027-01-04");
        // The clocks change on 25/10/2026.
        expect(datePlus("2026-10-19", 7)).toBe("2026-10-26");
        expect(weekText("2026-09-07", "2026-09-07")).toBe("Αυτή η εβδομάδα 7/9 – 13/9");
        expect(weekText("2026-09-14", "2026-09-07")).toBe("Η εβδομάδα 14/9 – 20/9");
    });
});

describe("CancellationsScreen", () => {
    it("shows what would change, and saves exactly that once the teacher agrees", async () => {
        const fake = serverRoutes({ [CURRENT]: [answer(200, WEEK), answer(200, CHANGED)],
            [PROPOSE]: answer(200, PROPOSED), [CONFIRM]: answer(204) });
        await cancelAnna("Με αναπλήρωση");

        expect(await screen.findByText("Από: Τρίτη 8/9, 16:00–17:00")).toBeTruthy();
        expect(screen.getByText("Σε: Παρασκευή 11/9, 10:00–11:00")).toBeTruthy();
        expect(screen.getByText("Κανένα άλλο μάθημα δεν αλλάζει ώρα.")).toBeTruthy();
        expect(screen.getByText(/Οι μαθητές δεν ειδοποιούνται μόνοι τους/)).toBeTruthy();
        expect(bodiesSentTo(fake, CONFIRM)).toEqual([]);

        await fireEvent.press(screen.getByText("Ναι, να γίνει"));

        const cancellations = [{ lessonId: 3, makeUp: true }];
        expect(bodiesSentTo(fake, PROPOSE)).toEqual([{ weekStart: "2026-09-07", cancellations }]);
        expect(bodiesSentTo(fake, CONFIRM)).toEqual([{ weekStart: "2026-09-07", cancellations,
            seen: { before: BEFORE, after: [BEFORE[1], { lessonId: 3, ...FRIDAY }] } }]);
        expect(await screen.findByText("Αναπληρώσεις")).toBeTruthy();
        await fireEvent.press(screen.getByRole("radio",
            { name: "Παρασκευή, 1 μάθημα, με αλλαγή" }));
        expect(screen.getByText("Παρασκευή 11/9")).toBeTruthy();
        expect(screen.getByText("Αναπλήρωση")).toBeTruthy();

        await fireEvent.press(screen.getByText("Στείλε τις αλλαγές στους μαθητές"));
        expect(router.push).toHaveBeenCalledWith("/week-emails");
    });

    it("leaves the week as it was when the teacher does not agree", async () => {
        const fake = serverRoutes({ [CURRENT]: answer(200, WEEK),
            [PROPOSE]: answer(200, { ...PROPOSED, makeUps: [], lessons: [GROUP] }) });
        await cancelAnna("Χωρίς αναπλήρωση");
        expect(await screen.findByText("Δεν θα γίνει")).toBeTruthy();

        await fireEvent.press(screen.getByText("Όχι, άσ' το όπως ήταν"));

        expect(screen.getByRole("button", CANCEL_ANNA)).toBeTruthy();
        expect(bodiesSentTo(fake, PROPOSE)).toEqual([{ weekStart: "2026-09-07",
            cancellations: [{ lessonId: 3, makeUp: false }] }]);
        expect(bodiesSentTo(fake, CONFIRM)).toEqual([]);
    });

    it("says so when no time was found, and which others move", async () => {
        serverRoutes({ [CURRENT]: answer(200, WEEK), [PROPOSE]: answer(200, { ...PROPOSED,
            lessons: [GROUP], makeUps: [], noMakeUp: [ANNA],
            moves: [{ lesson: GROUP, day: "THURSDAY", start: "18:00:00", end: "19:30:00" }] }) });
        await cancelAnna("Με αναπλήρωση");

        expect(await screen.findByText("Δεν βρέθηκε ώρα για αναπλήρωση")).toBeTruthy();
        expect(screen.getByText("Αλλάζουν ώρα και αυτά")).toBeTruthy();
        expect(screen.getByText("Σε: Πέμπτη 10/9, 18:00–19:30")).toBeTruthy();
        expect(screen.queryByText("Κανένα άλλο μάθημα δεν αλλάζει ώρα.")).toBeNull();
    });

    it("tells that a group is cancelled for everyone, and asks nothing without an answer",
        async () => {
            const fake = serverRoutes({ [CURRENT]: answer(200, WEEK) });
            await renderSignedIn(<CancellationsScreen />);

            await fireEvent.press(await screen.findByRole("radio", THURSDAY));
            await fireEvent.press(screen.getByRole("button", CANCEL_GROUP));

            expect(jest.mocked(Alert.alert).mock.calls[0]?.[1]).toContain("όλη την ομάδα");
            await answerTheDialog("Όχι, άσ' το");
            expect(bodiesSentTo(fake, PROPOSE)).toEqual([]);
        });

    it("shows the week as it is now when the proposal no longer holds", async () => {
        serverRoutes({ [CURRENT]: [answer(200, WEEK), answer(200, CHANGED)],
            [PROPOSE]: answer(200, PROPOSED),
            [CONFIRM]: answer(409, { code: "CHANGED_MEANWHILE" }) });
        await cancelAnna("Με αναπλήρωση");

        await fireEvent.press(await screen.findByText("Ναι, να γίνει"));

        expect(await screen.findByText(/Κάτι άλλαξε στο μεταξύ/)).toBeTruthy();
        expect(screen.queryByText("Ναι, να γίνει")).toBeNull();
        expect(screen.getByText("Αναπληρώσεις")).toBeTruthy();
    });

    it.each([
        ["was lost", () => Promise.reject(new TypeError("Network request failed"))],
        ["was broken", () => Promise.resolve(answer(502))],
    ])("shows what the server really has when the answer to a save %s", async (_, respond) => {
        const routes = serverRoutes({ [CURRENT]: [answer(200, WEEK), answer(200, CHANGED)],
            [PROPOSE]: answer(200, PROPOSED) });
        globalThis.fetch = jest.fn((url: string, init: { method: string }) =>
            (url.endsWith("/changes") ? respond() : routes(url, init))) as unknown as typeof fetch;
        await cancelAnna("Με αναπλήρωση");

        await fireEvent.press(await screen.findByText("Ναι, να γίνει"));

        // It was saved all the same: the teacher must see it, to tell the student.
        expect(await screen.findByText("Αναπληρώσεις")).toBeTruthy();
        expect(screen.getByText(/Δες εδώ αν έγινε η αλλαγή/)).toBeTruthy();
        expect(screen.queryByText("Ναι, να γίνει")).toBeNull();
    });

    it("says to look again, not that nothing changed, when the server was busy", async () => {
        serverRoutes({ [CURRENT]: answer(200, WEEK), [PROPOSE]: answer(200, PROPOSED),
            [CONFIRM]: answer(429, { code: "TOO_MANY_REQUESTS" }, { "Retry-After": "5" }) });
        await cancelAnna("Με αναπλήρωση");

        await fireEvent.press(await screen.findByText("Ναι, να γίνει"));

        expect(await screen.findByText(/άνοιξε ξανά αυτή την οθόνη/)).toBeTruthy();
    });

    it("asks to try a proposal again in seconds when the server was busy", async () => {
        serverRoutes({ [CURRENT]: answer(200, WEEK),
            [PROPOSE]: answer(429, { code: "TOO_MANY_REQUESTS" }, { "Retry-After": "5" }) });
        await cancelAnna("Με αναπλήρωση");

        expect(await screen.findByText(/ξανά σε λίγα δευτερόλεπτα/)).toBeTruthy();
    });

    it("never shows the old week after a save it could not read back", async () => {
        serverRoutes({ [CURRENT]: [answer(200, WEEK), answer(500), answer(500),
            answer(200, CHANGED)], [PROPOSE]: answer(200, PROPOSED), [CONFIRM]: answer(204) });
        await cancelAnna("Με αναπλήρωση");

        await fireEvent.press(await screen.findByText("Ναι, να γίνει"));
        expect(await screen.findByText(/Η αλλαγή αποθηκεύτηκε\. Δεν μπόρεσα/)).toBeTruthy();
        expect(screen.queryByRole("button", CANCEL_ANNA)).toBeNull();
        await fireEvent.press(screen.getByText("Δοκίμασε ξανά"));
        expect(await screen.findByText(/Η αλλαγή αποθηκεύτηκε\. Δεν μπόρεσα/)).toBeTruthy();
        await fireEvent.press(screen.getByText("Δοκίμασε ξανά"));

        expect(await screen.findByText("Αναπληρώσεις")).toBeTruthy();
    });

    it("names the cancelled lesson at the time the server has, not the screen", async () => {
        serverRoutes({ [CURRENT]: answer(200, WEEK), [PROPOSE]: answer(200, { ...PROPOSED,
            before: [{ lessonId: 3, ...FRIDAY }, BEFORE[1]], lessons: [GROUP], makeUps: [] }) });
        await cancelAnna("Χωρίς αναπλήρωση");

        expect(await screen.findByText("Παρασκευή 11/9, 10:00–11:00")).toBeTruthy();
        expect(screen.queryByText("Τρίτη 8/9, 16:00–17:00")).toBeNull();
    });

    it("proposes and saves once however many times the buttons are pressed", async () => {
        const fake = serverRoutes({ [CURRENT]: [answer(200, WEEK), answer(200, CHANGED)],
            [PROPOSE]: answer(200, PROPOSED), [CONFIRM]: answer(204) });
        await renderSignedIn(<CancellationsScreen />);
        await fireEvent.press(await screen.findByRole("button", CANCEL_ANNA));
        const yes = jest.mocked(Alert.alert).mock.calls[0]?.[2]
            ?.find((button) => button.text === "Με αναπλήρωση")?.onPress;

        await act(async () => {
            yes?.();
            yes?.();
        });
        expect(bodiesSentTo(fake, PROPOSE)).toHaveLength(1);
        const confirm = await screen.findByRole("button", { name: "Ναι, να γίνει" });
        await act(async () => {
            void fireEvent.press(confirm);
            void fireEvent.press(confirm);
        });

        expect(bodiesSentTo(fake, CONFIRM)).toHaveLength(1);
    });

    it("cancels in the week shown, and reads that week again", async () => {
        const NEXT = { ...WEEK, weekStart: "2026-09-14" };
        const fake = serverRoutes({ [CURRENT]: answer(200, WEEK),
            "GET /api/weeks/2026-09-14": [answer(200, NEXT),
                answer(200, { ...CHANGED, weekStart: "2026-09-14" })],
            [PROPOSE]: answer(200, { ...PROPOSED, weekStart: "2026-09-14" }),
            [CONFIRM]: answer(204) });
        await renderSignedIn(<CancellationsScreen />);
        await fireEvent.press(await screen.findByText("Επόμενη εβδομάδα"));

        await fireEvent.press(await screen.findByRole("button",
            { name: "Ακύρωση: Τρίτη 15/9, 16:00–17:00 · Αρχαία · Άννα" }));
        await answerTheDialog("Με αναπλήρωση");
        await fireEvent.press(await screen.findByText("Ναι, να γίνει"));

        expect(bodiesSentTo(fake, CONFIRM)).toMatchObject([{ weekStart: "2026-09-14" }]);
        expect(await screen.findByText("Η εβδομάδα 14/9 – 20/9")).toBeTruthy();
        expect(screen.getByText("Σε: Παρασκευή 18/9, 10:00–11:00")).toBeTruthy();
    });

    it("tries the next week again when it could not be read", async () => {
        serverRoutes({ [CURRENT]: answer(200, WEEK), "GET /api/weeks/2026-09-14":
            [answer(500), answer(200, { ...WEEK, weekStart: "2026-09-14" })] });
        await renderSignedIn(<CancellationsScreen />);

        await fireEvent.press(await screen.findByText("Επόμενη εβδομάδα"));
        await fireEvent.press(await screen.findByText("Δοκίμασε ξανά"));

        expect(await screen.findByText("Η εβδομάδα 14/9 – 20/9")).toBeTruthy();
    });

    it("says when it is too late to take the changes back", async () => {
        serverRoutes({ [CURRENT]: answer(200, { ...CHANGED, canUndo: false }) });
        await renderSignedIn(<CancellationsScreen />);

        expect(await screen.findByText(/δεν γυρίζουν πια πίσω/)).toBeTruthy();
        expect(screen.queryByText("Γύρνα την εβδομάδα όπως ήταν")).toBeNull();
    });

    it("names the trip that is missing and leads to it", async () => {
        serverRoutes({ [CURRENT]: answer(200, WEEK),
            [PROPOSE]: answer(409, { code: "NOT_READY" }),
            "GET /api/weeks/readiness": answer(200, {
                weekMissing: false, durationsMissing: false, schoolRegionMissing: false, regionsMissing: false,
                // Stops only a new timetable: not shown here.
                preferences: [{ studentId: 9, fullName: "Μάνος", priority: 1,
                    window: { day: "MONDAY", start: "10:00:00", end: "11:00:00" },
                    reason: "OUTSIDE_OFFERED_HOURS" }],
                missingTravelTimes: [{ region: "Γαλάτσι", otherRegion: "Παγκράτι" }],
            }) });
        await cancelAnna("Με αναπλήρωση");

        await fireEvent.press(await screen.findByLabelText(
            "Διόρθωσε: Λείπει ο χρόνος από Γαλάτσι έως Παγκράτι."));

        expect(router.push).toHaveBeenCalledWith("/travel");
        expect(screen.queryByText(/Μάνος/)).toBeNull();
        // Once the teacher went to fix it, the message no longer holds.
        expect(screen.queryByText(/λείπουν στοιχεία/)).toBeNull();
    });

    it("asks for a new timetable when this one no longer fits", async () => {
        serverRoutes({ [CURRENT]: answer(200, WEEK),
            [PROPOSE]: answer(409, { code: "NO_WEEK_FOUND" }) });
        await cancelAnna("Με αναπλήρωση");

        expect(await screen.findByText(/Φτιάξε νέο πρόγραμμα/)).toBeTruthy();
    });

    it("offers no button for a lesson that began, nor past two cancellations", async () => {
        serverRoutes({ [CURRENT]: answer(200, { ...WEEK, begunLessonIds: [3] }),
            "GET /api/weeks/2026-09-14": answer(200, { ...WEEK, weekStart: "2026-09-14",
                cancellationsLeft: 0 }) });
        await renderSignedIn(<CancellationsScreen />);

        // Άννα's lesson is in view, only without its button, and the screen says why.
        expect(await screen.findByText("16:00–17:00 · Αρχαία")).toBeTruthy();
        expect(screen.queryByRole("button", CANCEL_ANNA)).toBeNull();
        expect(screen.getByText(/Για ακύρωση, πάτησε άλλη μέρα/)).toBeTruthy();
        await fireEvent.press(screen.getByRole("radio", THURSDAY));
        expect(screen.getByRole("button", CANCEL_GROUP)).toBeTruthy();
        expect(screen.queryByText(/Για ακύρωση, πάτησε άλλη μέρα/)).toBeNull();
        expect(screen.queryByText("Προηγούμενη εβδομάδα")).toBeNull();

        await fireEvent.press(screen.getByText("Επόμενη εβδομάδα"));

        expect(await screen.findByText("Η εβδομάδα 14/9 – 20/9")).toBeTruthy();
        expect(screen.getByText("Τρίτη 15/9")).toBeTruthy();
        expect(screen.getByText(/δύο ακυρώσεις/)).toBeTruthy();
        expect(screen.queryByRole("button", { name: /^Ακύρωση/ })).toBeNull();

        await fireEvent.press(screen.getByText("Προηγούμενη εβδομάδα"));
        expect(await screen.findByText("Αυτή η εβδομάδα 7/9 – 13/9")).toBeTruthy();
    });

    it("opens this week on today, and any other on its first day with lessons", async () => {
        jest.mocked(today).mockReturnValue("WEDNESDAY");
        serverRoutes({ [CURRENT]: answer(200, WEEK),
            "GET /api/weeks/2026-09-14": answer(200, { ...WEEK, weekStart: "2026-09-14" }) });
        await renderSignedIn(<CancellationsScreen />);
        expect(await screen.findByText("Πέμπτη 10/9")).toBeTruthy();

        await fireEvent.press(screen.getByText("Επόμενη εβδομάδα"));

        expect(await screen.findByText("Τρίτη 15/9")).toBeTruthy();
        jest.mocked(today).mockReturnValue("MONDAY");
    });

    it("stays on the picked day after a no, and drops a failure with its day", async () => {
        serverRoutes({ [CURRENT]: answer(200, WEEK), [PROPOSE]: [answer(200, PROPOSED),
            answer(429, { code: "TOO_MANY_REQUESTS" }, { "Retry-After": "5" })] });
        await renderSignedIn(<CancellationsScreen />);
        await fireEvent.press(await screen.findByRole("radio", THURSDAY));
        await fireEvent.press(screen.getByRole("button", CANCEL_GROUP));
        await answerTheDialog("Με αναπλήρωση");
        await fireEvent.press(await screen.findByText("Όχι, άσ' το όπως ήταν"));

        await fireEvent.press(screen.getByRole("button", CANCEL_GROUP));
        await answerTheDialog("Με αναπλήρωση");
        expect(await screen.findByText(/ξανά σε λίγα δευτερόλεπτα/)).toBeTruthy();

        await fireEvent.press(screen.getByRole("radio", { name: "Τρίτη, 1 μάθημα" }));
        expect(screen.queryByText(/ξανά σε λίγα δευτερόλεπτα/)).toBeNull();
    });

    it("takes back all the changes of the week after a yes", async () => {
        const fake = serverRoutes({ [CURRENT]: [answer(200, CHANGED), answer(200, WEEK)],
            [UNDO]: answer(204) });
        await renderSignedIn(<CancellationsScreen />);
        const sent = () => fake.mock.calls.filter(([, init]) => init.method === "DELETE").length;

        await fireEvent.press(await screen.findByText("Γύρνα την εβδομάδα όπως ήταν"));
        expect(sent()).toBe(0);
        await answerTheDialog("Ναι, όπως ήταν");

        expect(sent()).toBe(1);
        expect(screen.queryByText("Αναπληρώσεις")).toBeNull();
    });

    it("leads to the choices when no timetable is in use", async () => {
        serverRoutes({});
        await renderSignedIn(<CancellationsScreen />);

        await fireEvent.press(await screen.findByText("Επιλογές προγράμματος"));

        expect(router.push).toHaveBeenCalledWith("/build");
    });
});
