import { Alert } from "react-native";
import { act, fireEvent, screen } from "@testing-library/react-native";

import {
    AdjustmentList, BuildStatus, LockedLesson, Timetable, TimetableChoices,
} from "../src/api/types";
import AdjustmentsScreen from "../src/screens/AdjustmentsScreen";
import BuildScreen from "../src/screens/BuildScreen";
import TimetableScreen from "../src/screens/TimetableScreen";
import { setAsideText } from "../src/texts";
import { isAvoided, isKept } from "../src/ui/LessonActions";
import { answer, bodiesSentTo, serverRoutes } from "../testing/fakeFetch";
import { router } from "../testing/router";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/clock", () => ({ today: () => "MONDAY" }));
jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

const BUILD = "GET /api/timetables/build";
const LIST = "GET /api/adjustments";
const LOCK = "POST /api/adjustments/locks";
const FORBID = "POST /api/adjustments/forbidden";

const ANNA = {
    id: 3, day: "TUESDAY" as const, start: "16:00:00", end: "17:00:00", subject: "Αρχαία",
    host: "Άννα", region: "Γαλάτσι",
    students: [{ studentId: 1, fullName: "Άννα", preferenceRank: 1 }],
};
const GROUP = {
    id: 4, day: "TUESDAY" as const, start: "17:00:00", end: "18:30:00", subject: "Φυσική",
    host: "Νίκος", region: "Γαλάτσι",
    students: [{ studentId: 2, fullName: "Νίκος", preferenceRank: 1 },
        { studentId: 5, fullName: "Ζωή", preferenceRank: 1 }],
};
const BEST: Timetable = {
    id: 7, lessons: [ANNA, GROUP], gaps: [], provenBest: true, needsRebuild: false, changes: [],
    wishesNotKept: { regions: [], days: [] },
};
const ANNA_LOCK: LockedLesson = { id: 30, day: "TUESDAY", start: "16:00:00", end: "17:00:00",
    subject: "Αρχαία", host: "Άννα", region: "Γαλάτσι", students: ["Άννα"] };
const ZOE_TIME = { id: 40, day: "TUESDAY" as const, start: "17:00:00", end: "18:30:00",
    student: "Ζωή", subject: "Φυσική" };
const NOTHING: AdjustmentList = { locks: [], forbidden: [] };
const KEPT: AdjustmentList = { locks: [ANNA_LOCK], forbidden: [] };

const KEEP_ANNA = { name: "Κράτα το εδώ: Τρίτη 16:00–17:00 · Αρχαία" };
const AVOID_ANNA = { name: "Όχι αυτή την ώρα: Τρίτη 16:00–17:00 · Αρχαία" };
const AVOID_GROUP = { name: "Όχι αυτή την ώρα: Τρίτη 17:00–18:30 · Φυσική" };

function built(changes: Partial<TimetableChoices> = {}, state: BuildStatus["state"] = "DONE") {
    const status: BuildStatus = {
        kind: "BUILD", state, failure: null, noMoreAlternatives: false,
        choices: { best: BEST, alternatives: [], setAsideLocks: [], adjustmentsChanged: false,
            ...changes },
    };
    return answer(200, status);
}

/** Presses a button of the dialog that Alert.alert showed last. */
async function answerTheDialog(text: string) {
    const buttons = jest.mocked(Alert.alert).mock.calls.at(-1)?.[2] ?? [];
    await act(async () => {
        buttons.find((button) => button.text === text)?.onPress?.();
    });
}

beforeEach(() => {
    jest.spyOn(Alert, "alert").mockReset().mockImplementation(() => undefined);
    router.push.mockClear();
});

describe("the lessons of the choices", () => {
    it("keeps a lesson, says so, and offers a new build instead of one more", async () => {
        const fake = serverRoutes({
            [BUILD]: [built(), built({ adjustmentsChanged: true })],
            [LIST]: [answer(200, NOTHING), answer(200, KEPT)],
            [LOCK]: answer(201, { id: 30 }),
        });
        await renderSignedIn(<BuildScreen />);
        expect(await screen.findByText("Κι άλλη εναλλακτική")).toBeTruthy();
        expect(screen.queryByText("Οι αλλαγές μου")).toBeNull();

        await fireEvent.press(screen.getByRole("button", KEEP_ANNA));

        expect(await screen.findByText("Το κρατάς εδώ.")).toBeTruthy();
        expect(bodiesSentTo(fake, LOCK)).toEqual([{ lessonId: 3 }]);
        expect(screen.getByText(/Θα μετρήσει στο επόμενο πρόγραμμα/)).toBeTruthy();
        expect(screen.getByText("Φτιάξε νέο πρόγραμμα")).toBeTruthy();
        expect(screen.queryByText("Κι άλλη εναλλακτική")).toBeNull();
        // Only the opposite is offered for it now.
        expect(screen.queryByRole("button", KEEP_ANNA)).toBeNull();
        expect(screen.getByRole("button", AVOID_ANNA)).toBeTruthy();

        await fireEvent.press(screen.getByText("Οι αλλαγές μου"));
        expect(router.push).toHaveBeenCalledWith("/adjustments");
    });

    it("forbids the time of a lesson of one student without a question", async () => {
        const fake = serverRoutes({ [BUILD]: built(), [LIST]: answer(200, NOTHING),
            [FORBID]: answer(204) });
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByRole("button", AVOID_ANNA));

        expect(bodiesSentTo(fake, FORBID)).toEqual([{ lessonId: 3 }]);
        expect(Alert.alert).not.toHaveBeenCalled();
    });

    it("drops a failure when the teacher goes on to another day", async () => {
        serverRoutes({ [BUILD]: built(), [LIST]: answer(200, NOTHING),
            [LOCK]: answer(409, { code: "CHANGED_MEANWHILE" }) });
        await renderSignedIn(<BuildScreen />);
        await fireEvent.press(await screen.findByRole("button", KEEP_ANNA));
        expect(await screen.findByText(/Κάτι άλλαξε σε αυτό το μάθημα/)).toBeTruthy();

        await fireEvent.press(screen.getByRole("radio", { name: "Τετάρτη, κανένα μάθημα" }));

        expect(screen.queryByText(/Κάτι άλλαξε σε αυτό το μάθημα/)).toBeNull();
    });

    it("says first that a group's time is forbidden to all of them", async () => {
        const fake = serverRoutes({ [BUILD]: built(), [LIST]: answer(200, NOTHING),
            [FORBID]: answer(204) });
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByRole("button", AVOID_GROUP));
        expect(jest.mocked(Alert.alert).mock.calls[0]?.[1])
            .toMatch(/Νίκος, Ζωή.*δεν θα έχει Φυσική Τρίτη 17:00–18:30\.$/);
        await answerTheDialog("Άκυρο");
        expect(bodiesSentTo(fake, FORBID)).toEqual([]);

        await fireEvent.press(screen.getByRole("button", AVOID_GROUP));
        // A second press while the question is open asks nothing more.
        await fireEvent.press(screen.getByRole("button", AVOID_GROUP));
        expect(Alert.alert).toHaveBeenCalledTimes(2);
        await answerTheDialog("Ναι, για όλους");
        expect(bodiesSentTo(fake, FORBID)).toEqual([{ lessonId: 4 }]);
    });

    it("starts no build until the change is answered, nor one more before it is read", async () => {
        const waiting: Record<string, (given: ReturnType<typeof answer>) => void> = {};
        const routes = serverRoutes({ [BUILD]: built(), [LIST]: answer(200, NOTHING) });
        let builds = 0;
        globalThis.fetch = jest.fn((url: string, init: { method: string }) => {
            const isBuild = init.method === "GET" && url.endsWith("/build");
            builds += isBuild ? 1 : 0;
            // The change itself, and the reading of the build after it, are answered by hand.
            return init.method === "POST" || (isBuild && builds > 1)
                ? new Promise((resolve) => {
                    waiting[init.method] = resolve;
                })
                : routes(url, init);
        }) as unknown as typeof fetch;
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByRole("button", KEEP_ANNA));
        expect(screen.getByRole("button", { name: "Κι άλλη εναλλακτική" })).toBeDisabled();
        expect(screen.getByRole("button", AVOID_GROUP)).toBeDisabled();

        await act(async () => waiting.POST?.(answer(201, { id: 30 })));
        expect(screen.queryByText("Κι άλλη εναλλακτική")).toBeNull();
        expect(screen.getByRole("button", { name: "Φτιάξε νέο πρόγραμμα" })).toBeEnabled();

        await act(async () => waiting.GET?.(built({ adjustmentsChanged: true })));
        expect(screen.queryByText("Κι άλλη εναλλακτική")).toBeNull();
    });

    it("have no buttons in the timetable in use", async () => {
        serverRoutes({ "GET /api/timetables/active": answer(200, BEST) });
        await renderSignedIn(<TimetableScreen />);

        expect(await screen.findByText("16:00–17:00 · Αρχαία")).toBeTruthy();
        expect(screen.queryByRole("button", { name: /Κράτα|Όχι αυτή/ })).toBeNull();
    });

    it("offers no buttons while the build runs, since a change would stop it", async () => {
        serverRoutes({ [BUILD]: built({}, "RUNNING"), [LIST]: answer(200, NOTHING) });
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText("16:00–17:00 · Αρχαία")).toBeTruthy();
        expect(screen.queryByRole("button", KEEP_ANNA)).toBeNull();
    });

    it("reads the choices again when a new build replaced the lesson", async () => {
        const REBUILT = { ...BEST, id: 20, lessons: [{ ...ANNA, id: 21 }] };
        serverRoutes({ [BUILD]: [built(), built({ best: REBUILT })],
            [LIST]: answer(200, NOTHING), [LOCK]: answer(404, { code: "NOT_FOUND" }) });
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByRole("button", KEEP_ANNA));

        expect(await screen.findByText(/Οι επιλογές άλλαξαν στο μεταξύ/)).toBeTruthy();
        expect(screen.queryByText("17:00–18:30 · Φυσική")).toBeNull();
    });

    it("says why at the lesson when a student of it was erased", async () => {
        serverRoutes({
            [BUILD]: [built(), built({ best: { ...BEST, needsRebuild: true },
                adjustmentsChanged: true })],
            [LIST]: answer(200, NOTHING),
            [LOCK]: answer(409, { code: "CHANGED_MEANWHILE" }),
        });
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByRole("button", KEEP_ANNA));

        expect(await screen.findByText(/ίσως σβήστηκε μαθητής του/)).toBeTruthy();
        expect(screen.getByText(/Σβήστηκαν μαθητές ή μαθήματα/)).toBeTruthy();
        expect(screen.getByText("Φτιάξε νέο πρόγραμμα")).toBeTruthy();
    });

    it("says which kept lessons the build could not keep, and why", async () => {
        const OLDER = { ...ANNA_LOCK, id: 29, start: "16:30:00", end: "17:30:00" };
        serverRoutes({
            [BUILD]: built({ setAsideLocks: [
                { lock: OLDER, reason: "OVERLAP", conflictsWithLockIds: [30] }] }),
            [LIST]: answer(200, { locks: [OLDER, ANNA_LOCK], forbidden: [] }),
        });
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText("Τρίτη 16:30–17:30 · Αρχαία · Άννα")).toBeTruthy();
        expect(await screen.findByText("Πέφτει στην ίδια ώρα με το μάθημα «Τρίτη 16:00–17:00 · "
            + "Αρχαία», που κράτησες μετά.")).toBeTruthy();
    });
});

describe("isKept and isAvoided", () => {
    it("know a kept lesson by its time, home and students, in any order", () => {
        const lock = { ...ANNA_LOCK, start: "17:00:00", end: "18:30:00", subject: "Φυσική",
            host: "Νίκος", students: ["Ζωή", "Νίκος"] };
        expect(isKept(GROUP, { locks: [lock], forbidden: [] })).toBe(true);
        expect(isKept(GROUP, { locks: [{ ...lock, host: "Ζωή" }], forbidden: [] })).toBe(false);
        // The host moved: the server would keep it at the old home only.
        expect(isKept(GROUP, { locks: [{ ...lock, region: "Νέο Ηράκλειο" }], forbidden: [] }))
            .toBe(false);
        expect(isKept(GROUP, { locks: [{ ...lock, students: ["Νίκος"] }], forbidden: [] }))
            .toBe(false);
    });

    it("take a time for avoided only when it is for every student, touching not counted", () => {
        const nikos = { ...ZOE_TIME, id: 41, student: "Νίκος" };
        expect(isAvoided(GROUP, { locks: [], forbidden: [ZOE_TIME] })).toBe(false);
        expect(isAvoided(GROUP, { locks: [], forbidden: [ZOE_TIME, nikos] })).toBe(true);
        expect(isAvoided(GROUP, { locks: [], forbidden: [ZOE_TIME,
            { ...nikos, start: "18:30:00", end: "19:30:00" }] })).toBe(false);
        expect(isAvoided({ ...GROUP, students: [] }, NOTHING)).toBe(false);
    });
});

describe("setAsideText", () => {
    it("speaks of a newer lesson in general when it is not known which", () => {
        expect(setAsideText("NO_TIME_TO_TRAVEL"))
            .toBe("Δεν προλαβαίνεις τη διαδρομή από ή προς άλλο μάθημα που κράτησες μετά.");
    });
});

describe("AdjustmentsScreen", () => {
    it("lists what is kept and avoided, and takes one back", async () => {
        const fake = serverRoutes({
            [LIST]: [answer(200, { locks: [ANNA_LOCK], forbidden: [ZOE_TIME] }),
                answer(200, KEPT)],
            "DELETE /api/adjustments/forbidden/40": answer(204),
        });
        await renderSignedIn(<AdjustmentsScreen />);
        expect(await screen.findByText("Τρίτη 16:00–17:00 · Αρχαία · Άννα")).toBeTruthy();

        await fireEvent.press(screen.getByRole("button",
            { name: "Βγάλε: Τρίτη 17:00–18:30 · Φυσική · Ζωή" }));

        expect(screen.queryByText("Όχι αυτές τις ώρες")).toBeNull();
        expect(fake.mock.calls.some(([url, init]) => init.method === "DELETE"
            && url.endsWith("/forbidden/40"))).toBe(true);
    });

    it("takes a change that is gone already for done", async () => {
        serverRoutes({ [LIST]: [answer(200, KEPT), answer(200, NOTHING)] });
        await renderSignedIn(<AdjustmentsScreen />);

        await fireEvent.press(await screen.findByText("Βγάλε"));

        expect(await screen.findByText(/Δεν έχεις ζητήσει καμία αλλαγή/)).toBeTruthy();
        expect(screen.queryByText(/δεν υπάρχει πια/)).toBeNull();
    });

    it("says so when a change could not be taken back", async () => {
        serverRoutes({ [LIST]: answer(200, KEPT),
            "DELETE /api/adjustments/locks/30": answer(500, { code: "SERVER_ERROR" }) });
        await renderSignedIn(<AdjustmentsScreen />);

        await fireEvent.press(await screen.findByText("Βγάλε"));

        expect(await screen.findByText(/από τη δική μας πλευρά/)).toBeTruthy();
        expect(screen.getByText("Τρίτη 16:00–17:00 · Αρχαία · Άννα")).toBeTruthy();
    });

    it("removes them all only after a yes", async () => {
        const fake = serverRoutes({ [LIST]: [answer(200, KEPT), answer(200, NOTHING)],
            "DELETE /api/adjustments": answer(204) });
        await renderSignedIn(<AdjustmentsScreen />);

        await fireEvent.press(await screen.findByText("Βγάλ' τες όλες"));
        expect(fake.mock.calls.some(([, init]) => init.method === "DELETE")).toBe(false);
        await answerTheDialog("Βγάλ' τες όλες");

        expect(await screen.findByText(/Δεν έχεις ζητήσει καμία αλλαγή/)).toBeTruthy();
    });
});
