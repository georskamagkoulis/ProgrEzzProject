import { Alert } from "react-native";
import { act, fireEvent, screen } from "@testing-library/react-native";

import { BuildStatus, Timetable } from "../src/api/types";
import { ASK_TIMEOUT_MS, POLL_MS } from "../src/api/useBuildStatus";
import BuildScreen, { newestId } from "../src/screens/BuildScreen";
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
const ACTIVE = "GET /api/timetables/active";
const DRAFTS = "GET /api/timetables/drafts";

function seat(studentId: number, fullName: string) {
    return { studentId, fullName, preferenceRank: 1 };
}

const BEST: Timetable = {
    id: 7,
    lessons: [
        {
            id: 2, day: "THURSDAY", start: "19:00:00", end: "20:00:00", subject: "Αρχαία",
            host: "Ελένη", region: "Γαλάτσι", students: [seat(3, "Ελένη")],
        },
        {
            id: 1, day: "TUESDAY", start: "17:00:00", end: "18:30:00", subject: "Φυσική",
            host: "Νίκος", region: "Νέο Ηράκλειο", students: [seat(2, "Νίκος"), seat(4, "Ζωή")],
        },
        {
            id: 3, day: "TUESDAY", start: "16:00:00", end: "17:00:00", subject: "Αρχαία",
            host: "Άννα", region: "Γαλάτσι", students: [seat(1, "Άννα")],
        },
    ],
    gaps: [{ studentId: 5, fullName: "Μάνος", subject: "Αρχαία", missingLessons: 2 }],
    provenBest: true,
    needsRebuild: false,
    changes: [],
    wishesNotKept: { regions: [], days: [] },
};

function status(state: BuildStatus["state"], best: Timetable | null,
    failure: BuildStatus["failure"] = null): BuildStatus {
    return {
        kind: "BUILD", state, failure, noMoreAlternatives: false,
        choices: best === null ? null : { best, alternatives: [], setAsideLocks: [],
            adjustmentsChanged: false },
    };
}

/** How many times the app called one route, such as "GET /api/timetables/build". */
function timesAsked(fake: jest.Mock, route: string): number {
    return fake.mock.calls
        .filter(([url, init]) => `${init.method} ${new URL(url).pathname}` === route).length;
}

/** Lets the app ask once more, as POLL_MS pass. */
async function aRoundLater() {
    await act(async () => {
        jest.advanceTimersByTime(POLL_MS);
    });
}

describe("BuildScreen", () => {
    beforeEach(() => jest.useFakeTimers());
    afterEach(() => jest.useRealTimers());

    it("asks until the build is done, and shows the best as soon as it is saved", async () => {
        const fake = serverRoutes({
            [BUILD]: [
                answer(200, status("RUNNING", null)),
                answer(200, status("RUNNING", BEST)),
                answer(200, status("DONE", BEST)),
            ],
        });
        await renderSignedIn(<BuildScreen />);
        expect(await screen.findByText(/Φτιάχνεται το πρόγραμμα/)).toBeTruthy();

        await aRoundLater();
        expect(await screen.findByText(/Ψάχνονται ακόμα εναλλακτικές/)).toBeTruthy();
        expect(screen.getByText("Τρίτη")).toBeTruthy();
        expect(screen.getByText("16:00–17:00 · Αρχαία")).toBeTruthy();
        expect(screen.getByText("Νίκος, Ζωή")).toBeTruthy();
        expect(screen.getByText("Στο σπίτι: Νίκος, Νέο Ηράκλειο")).toBeTruthy();
        expect(screen.getByText("Μάνος: Αρχαία, 2 μαθήματα")).toBeTruthy();

        await aRoundLater();
        expect(await screen.findByText("Το πρόγραμμα είναι έτοιμο.")).toBeTruthy();
        await aRoundLater();
        // Done: no more asking.
        expect(timesAsked(fake, BUILD)).toBe(3);
    });

    it("stops asking when the screen goes away", async () => {
        const fake = serverRoutes({ [BUILD]: answer(200, status("RUNNING", null)) });
        await renderSignedIn(<BuildScreen />);
        await screen.findByText(/Φτιάχνεται το πρόγραμμα/);

        await act(async () => screen.unmount());
        await aRoundLater();
        await aRoundLater();

        expect(timesAsked(fake, BUILD)).toBe(1);
    });

    it("forgets what it showed when the server no longer knows the build", async () => {
        serverRoutes({
            [BUILD]: [answer(200, status("RUNNING", null)), answer(404, { code: "NOT_FOUND" })],
        });
        await renderSignedIn(<BuildScreen />);
        await screen.findByText(/Φτιάχνεται το πρόγραμμα/);

        await aRoundLater();

        expect(await screen.findByText("Δεν έχεις φτιάξει πρόγραμμα ακόμα.")).toBeTruthy();
        expect(screen.queryByText(/Φτιάχνεται το πρόγραμμα/)).toBeNull();
    });

    it("says it waits its turn behind another teacher's build", async () => {
        serverRoutes({ [BUILD]: answer(200, status("QUEUED", null)) });
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText(/Περιμένει τη σειρά του/)).toBeTruthy();
    });

    it("says why the build failed, keeps what was saved, and makes it again", async () => {
        const fake = serverRoutes({
            [BUILD]: [
                answer(200, status("FAILED", BEST, "CHANGED_MEANWHILE")),
                answer(200, status("RUNNING", null)),
            ],
            "POST /api/timetables/build": answer(202, status("QUEUED", null)),
        });
        await renderSignedIn(<BuildScreen />);
        expect(await screen.findByText(/Άλλαξαν στοιχεία όσο φτιαχνόταν/)).toBeTruthy();
        expect(screen.getByText("Το καλύτερο")).toBeTruthy();

        await fireEvent.press(screen.getByText("Φτιάξε νέο πρόγραμμα"));

        expect(await screen.findByText(/Φτιάχνεται το πρόγραμμα/)).toBeTruthy();
        expect(fake.mock.calls.map(([url, init]) => `${init.method} ${new URL(url).pathname}`))
            .toEqual([BUILD, ACTIVE, "GET /api/adjustments", "POST /api/timetables/build", BUILD]);
    });

    it("offers to make one when there was never a build", async () => {
        serverRoutes({});
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText("Δεν έχεις φτιάξει πρόγραμμα ακόμα.")).toBeTruthy();
        expect(screen.getByText("Φτιάξε πρόγραμμα")).toBeTruthy();
    });

    it("reads the latest build from the database when the server knows of none", async () => {
        serverRoutes({ [DRAFTS]: answer(200, { best: BEST, alternatives: [], setAsideLocks: [],
            adjustmentsChanged: false }) });
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText(/Οι επιλογές του τελευταίου προγράμματος/)).toBeTruthy();
        expect(screen.getByText("16:00–17:00 · Αρχαία")).toBeTruthy();
    });

    it("says so when the server stops answering during a build, and recovers", async () => {
        const routes = serverRoutes({
            [BUILD]: [answer(200, status("RUNNING", null)), answer(200, status("DONE", BEST))],
        });
        let off = false;
        // A server that is off gives no answer at all, not even a refusal.
        globalThis.fetch = jest.fn((url: string, init: { method: string }) =>
            (off ? new Promise(() => undefined) : routes(url, init))) as unknown as typeof fetch;
        await renderSignedIn(<BuildScreen />);
        await screen.findByText(/Φτιάχνεται το πρόγραμμα/);

        off = true;
        await aRoundLater();
        await act(async () => {
            jest.advanceTimersByTime(ASK_TIMEOUT_MS);
        });

        expect(await screen.findByText(/Δεν υπάρχει σύνδεση/)).toBeTruthy();
        expect(screen.queryByText(/Φτιάχνεται το πρόγραμμα/)).toBeNull();

        off = false;
        await aRoundLater();

        expect(await screen.findByText("Το πρόγραμμα είναι έτοιμο.")).toBeTruthy();
        expect(screen.queryByText(/Δεν υπάρχει σύνδεση/)).toBeNull();
    });

    it("finds the build that started although the answer was lost", async () => {
        const routes = serverRoutes({
            [BUILD]: [
                answer(200, status("FAILED", BEST, "CHANGED_MEANWHILE")),
                answer(200, status("RUNNING", null)),
            ],
        });
        globalThis.fetch = jest.fn((url: string, init: { method: string }) =>
            (init.method === "POST" ? Promise.reject(new TypeError("Network request failed"))
                : routes(url, init))) as unknown as typeof fetch;
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByText("Φτιάξε νέο πρόγραμμα"));

        expect(await screen.findByText(/Φτιάχνεται το πρόγραμμα/)).toBeTruthy();
        expect(screen.queryByText(/Δεν υπάρχει σύνδεση/)).toBeNull();
    });

    it("keeps asking after a network failure", async () => {
        const routes = serverRoutes({ [BUILD]: answer(200, status("DONE", BEST)) });
        globalThis.fetch = jest.fn(routes)
            .mockRejectedValueOnce(new TypeError("Network request failed")) as unknown as
            typeof fetch;
        await renderSignedIn(<BuildScreen />);
        expect(await screen.findByText(/Δεν υπάρχει σύνδεση/)).toBeTruthy();

        await aRoundLater();

        expect(await screen.findByText("Το καλύτερο")).toBeTruthy();
        expect(screen.queryByText(/Δεν υπάρχει σύνδεση/)).toBeNull();
    });
});

describe("BuildScreen choices", () => {
    const ALTERNATIVE: Timetable = {
        ...BEST,
        id: 8,
        lessons: [{ ...BEST.lessons[2]!, id: 9, day: "WEDNESDAY" }],
        gaps: [],
    };
    const BUILT = {
        best: BEST,
        alternatives: [{ timetable: ALTERNATIVE, pays: { lessonsAlone: 0, brokenWishes: 0,
            preferenceSteps: 2, travelMinutes: -15 } }],
        setAsideLocks: [], adjustmentsChanged: false,
    };
    const DONE: BuildStatus = { ...status("DONE", BEST), choices: BUILT };

    /** Presses a button of the dialog that Alert.alert showed last. */
    async function answerTheDialog(text: string) {
        const buttons = jest.mocked(Alert.alert).mock.calls.at(-1)?.[2] ?? [];
        await act(async () => {
            buttons.find((button) => button.text === text)?.onPress?.();
        });
    }

    afterEach(() => jest.useRealTimers());

    beforeEach(() => {
        jest.useFakeTimers();
        jest.spyOn(Alert, "alert").mockImplementation(() => undefined);
        router.push.mockClear();
    });

    it("names the wishes that the shown timetable does not keep, and their lessons", async () => {
        const broken: Timetable = {
            ...BEST,
            wishesNotKept: {
                regions: [{ region: "Γαλάτσι", rule: "ONLY_ON", days: ["THURSDAY"],
                    lessonIds: [3] }],
                days: [{ day: "TUESDAY", atMost: 1, lessonIds: [1, 3] }],
            },
        };
        serverRoutes({
            [BUILD]: answer(200, { ...DONE, choices: { ...BUILT, best: broken } }),
        });
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText("Γαλάτσι: μόνο Πέμπτη")).toBeTruthy();
        expect(screen.getByText("Τρίτη 16:00–17:00 · Αρχαία")).toBeTruthy();
        expect(screen.getByText("Τρίτη: το πολύ 1 μάθημα")).toBeTruthy();
        expect(screen.getByText("Έχει 2 μαθήματα.")).toBeTruthy();

        await fireEvent.press(screen.getByText("Εναλλακτική 1"));
        expect(screen.queryByText(/που δεν τηρεί/)).toBeNull();
    });

    it("shows an alternative with what it costs next to the best", async () => {
        serverRoutes({ [BUILD]: answer(200, DONE) });
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByRole("radio", { name: "Εναλλακτική 1" }));

        expect(screen.getByText("Σε σχέση με το καλύτερο: χειρότερες ώρες για κάποιους "
            + "μαθητές, 15 λεπτά λιγότερη μετακίνηση.")).toBeTruthy();
        // Still on the day of the other choice, to compare them.
        expect(screen.getByText("Τρίτη")).toBeTruthy();
        expect(screen.getByRole("radio", { name: "Τετάρτη, 1 μάθημα" })).toBeTruthy();
    });

    it("uses the chosen timetable and shows it", async () => {
        const fake = serverRoutes({ [BUILD]: answer(200, DONE),
            "PUT /api/timetables/active": answer(204) });
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByText("Αυτό θέλω"));

        expect(bodiesSentTo(fake, "PUT /api/timetables/active"))
            .toEqual([{ timetableId: 7, rebuildAccepted: false }]);
        expect(router.push).toHaveBeenCalledWith("/timetable");
        expect(Alert.alert).not.toHaveBeenCalled();
    });

    it("asks first when the timetable needs rebuilding, and sends the yes", async () => {
        const fake = serverRoutes({
            [BUILD]: answer(200, { ...DONE, choices: { ...BUILT,
                best: { ...BEST, needsRebuild: true } } }),
            "PUT /api/timetables/active": answer(204),
        });
        await renderSignedIn(<BuildScreen />);
        expect(await screen.findByText(/Σβήστηκαν μαθητές ή μαθήματα/)).toBeTruthy();

        await fireEvent.press(screen.getByText("Αυτό θέλω"));
        await answerTheDialog("Ναι, αυτό θέλω");

        expect(bodiesSentTo(fake, "PUT /api/timetables/active"))
            .toEqual([{ timetableId: 7, rebuildAccepted: true }]);
        expect(router.push).toHaveBeenCalledWith("/timetable");
    });

    it("sends nothing when the teacher says no", async () => {
        const fake = serverRoutes({
            [BUILD]: answer(200, { ...DONE, choices: { ...BUILT,
                best: { ...BEST, needsRebuild: true } } }),
        });
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByText("Αυτό θέλω"));
        await answerTheDialog("Όχι");

        expect(timesAsked(fake, "PUT /api/timetables/active")).toBe(0);
        expect(router.push).not.toHaveBeenCalled();
    });

    it("asks when the server found out first that it needs rebuilding", async () => {
        const fake = serverRoutes({
            [BUILD]: answer(200, DONE),
            "PUT /api/timetables/active": [answer(409, { code: "NEEDS_REBUILD" }), answer(204)],
        });
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByText("Αυτό θέλω"));
        await answerTheDialog("Ναι, αυτό θέλω");

        expect(bodiesSentTo(fake, "PUT /api/timetables/active")).toEqual([
            { timetableId: 7, rebuildAccepted: false },
            { timetableId: 7, rebuildAccepted: true },
        ]);
        expect(router.push).toHaveBeenCalledWith("/timetable");
    });

    it("says which one is in use instead of offering it", async () => {
        serverRoutes({ [BUILD]: answer(200, DONE), [ACTIVE]: answer(200, BEST) });
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText("Αυτό είναι το πρόγραμμα που χρησιμοποιείς τώρα."))
            .toBeTruthy();
        expect(screen.queryByText("Αυτό θέλω")).toBeNull();
    });

    it("asks for one more alternative and follows it", async () => {
        const fake = serverRoutes({
            [BUILD]: [answer(200, DONE),
                answer(200, { ...DONE, kind: "ANOTHER", state: "RUNNING" })],
            "POST /api/timetables/another": answer(202),
        });
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByText("Κι άλλη εναλλακτική"));

        expect(await screen.findByText("Ψάχνεται μία ακόμα εναλλακτική.")).toBeTruthy();
        expect(timesAsked(fake, "POST /api/timetables/another")).toBe(1);
        expect(screen.queryByText("Κι άλλη εναλλακτική")).toBeNull();
    });

    it("stays on the same timetable when a cheaper alternative comes before it", async () => {
        const CHEAPER: Timetable = { ...ALTERNATIVE, id: 10,
            lessons: [{ ...BEST.lessons[2]!, id: 11, day: "FRIDAY" }] };
        serverRoutes({
            [BUILD]: [answer(200, DONE),
                answer(200, { ...DONE, kind: "ANOTHER", state: "RUNNING" }),
                answer(200, { ...DONE, kind: "ANOTHER", choices: { ...BUILT, alternatives: [
                    { timetable: CHEAPER, pays: { lessonsAlone: 0, brokenWishes: 0,
                        preferenceSteps: 0, travelMinutes: 5 } },
                    ...BUILT.alternatives,
                ] } })],
            "POST /api/timetables/another": answer(202),
        });
        await renderSignedIn(<BuildScreen />);
        await fireEvent.press(await screen.findByRole("radio", { name: "Εναλλακτική 1" }));

        await fireEvent.press(screen.getByText("Κι άλλη εναλλακτική"));
        await aRoundLater();

        expect(await screen.findByText("Βρέθηκε μία ακόμα εναλλακτική.")).toBeTruthy();
        expect(screen.getByRole("radio", { name: "Εναλλακτική 2" }))
            .toHaveProp("accessibilityState", { checked: true });
        // Still on the day of the other choice, to compare them.
        expect(screen.getByText("Τρίτη")).toBeTruthy();
        expect(screen.getByRole("radio", { name: "Τετάρτη, 1 μάθημα" })).toBeTruthy();
        // The new one took the first place: it is marked, and not opened by itself.
        expect(screen.getByRole("radio", { name: "Εναλλακτική 1 (νέα)" }))
            .toHaveProp("accessibilityState", { checked: false });
    });

    it("marks an alternative as new only once one more was found", () => {
        expect(newestId({ ...DONE, kind: "ANOTHER" })).toBe(8);
        expect(newestId(DONE)).toBeUndefined();
        expect(newestId({ ...DONE, kind: "ANOTHER", state: "RUNNING" })).toBeUndefined();
        expect(newestId({ ...DONE, kind: "ANOTHER", state: "FAILED" })).toBeUndefined();
        expect(newestId({ ...DONE, kind: "ANOTHER", noMoreAlternatives: true }))
            .toBeUndefined();
        expect(newestId(undefined)).toBeUndefined();
    });

    it("reads the choices again when the chosen one no longer exists", async () => {
        const fake = serverRoutes({
            [BUILD]: answer(200, DONE),
            "PUT /api/timetables/active": answer(404, { code: "NOT_FOUND" }),
        });
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByText("Αυτό θέλω"));

        expect(await screen.findByText(/Οι επιλογές άλλαξαν στο μεταξύ/)).toBeTruthy();
        expect(timesAsked(fake, BUILD)).toBe(2);
        expect(router.push).not.toHaveBeenCalled();
    });

    /** The choices of a later build: the same timetables with new ids. */
    const REBUILT: BuildStatus = { ...DONE, choices: { ...BUILT,
        best: { ...BEST, id: 20 },
        alternatives: BUILT.alternatives.map((alternative) => ({ ...alternative,
            timetable: { ...alternative.timetable, id: 21 } })),
    } };

    it.each([
        ["no longer exists", answer(404, { code: "NOT_FOUND" })],
        ["changed", answer(409, { code: "CHANGED_MEANWHILE" })],
    ])("still says why once a new build replaced one that %s", async (_, refusal) => {
        serverRoutes({
            [BUILD]: [answer(200, DONE), answer(200, REBUILT)],
            "PUT /api/timetables/active": refusal,
        });
        await renderSignedIn(<BuildScreen />);
        await fireEvent.press(await screen.findByRole("radio", { name: "Εναλλακτική 1" }));

        await fireEvent.press(screen.getByText("Αυτό θέλω"));

        // The picked one is gone: the new best shows, and is marked as the one shown.
        expect(await screen.findByText("Τρίτη")).toBeTruthy();
        expect(screen.getByRole("radio", { name: "Το καλύτερο" }))
            .toHaveProp("accessibilityState", { checked: true });
        expect(screen.getByText(/Οι επιλογές άλλαξαν στο μεταξύ/)).toBeTruthy();

        await fireEvent.press(screen.getByRole("radio", { name: "Εναλλακτική 1" }));
        expect(screen.queryByText(/Οι επιλογές άλλαξαν στο μεταξύ/)).toBeNull();
    });

    it("keeps the last choices when a new build fails before it saves any", async () => {
        serverRoutes({
            [BUILD]: answer(200, status("FAILED", null, "NOTHING_FOUND")),
            [DRAFTS]: answer(200, BUILT),
        });
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText(/Οι επιλογές του τελευταίου προγράμματος/)).toBeTruthy();
        expect(screen.getByText("Αυτό θέλω")).toBeTruthy();
        expect(screen.getByText("Φτιάξε νέο πρόγραμμα")).toBeTruthy();
    });

    it("says what to do when the students' options are too many", async () => {
        serverRoutes({
            [BUILD]: answer(200, status("FAILED", null, "TOO_MANY_OPTIONS")),
            [DRAFTS]: answer(404),
        });
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText(/πάρα πολλοί για ένα πρόγραμμα/)).toBeTruthy();
    });

    it("asks once however many times the button is pressed", async () => {
        const fake = serverRoutes({
            [BUILD]: answer(200, { ...DONE, choices: { ...BUILT,
                best: { ...BEST, needsRebuild: true } } }),
            "PUT /api/timetables/active": answer(204),
        });
        jest.mocked(Alert.alert).mockClear();
        await renderSignedIn(<BuildScreen />);
        const button = await screen.findByRole("button", { name: "Αυτό θέλω" });

        await fireEvent.press(button);
        await fireEvent.press(button);
        expect(Alert.alert).toHaveBeenCalledTimes(1);
        // Nor may another one be chosen meanwhile.
        await fireEvent.press(screen.getByRole("radio", { name: "Εναλλακτική 1" }));
        expect(screen.getByRole("button", { name: "Αυτό θέλω" })).toBeDisabled();

        await answerTheDialog("Ναι, αυτό θέλω");
        expect(timesAsked(fake, "PUT /api/timetables/active")).toBe(1);
        expect(router.push).toHaveBeenCalledTimes(1);
    });

    it("opens nothing once the teacher left the screen", async () => {
        let respond: (given: ReturnType<typeof answer>) => void = () => undefined;
        const routes = serverRoutes({ [BUILD]: answer(200, DONE) });
        globalThis.fetch = jest.fn((url: string, init: { method: string }) =>
            init.method === "PUT"
                ? new Promise((resolve) => {
                    respond = resolve;
                })
                : routes(url, init)) as unknown as typeof fetch;
        await renderSignedIn(<BuildScreen />);
        await fireEvent.press(await screen.findByText("Αυτό θέλω"));

        await act(async () => screen.unmount());
        await act(async () => respond(answer(204)));

        expect(router.push).not.toHaveBeenCalled();
    });

    it("says there is no internet when the choice could not be sent", async () => {
        const routes = serverRoutes({ [BUILD]: answer(200, DONE) });
        globalThis.fetch = jest.fn(async (url: string, init: { method: string }) => {
            if (init.method === "PUT") {
                throw new TypeError("Network request failed");
            }
            return routes(url, init);
        }) as unknown as typeof fetch;
        await renderSignedIn(<BuildScreen />);

        await fireEvent.press(await screen.findByText("Αυτό θέλω"));

        expect(await screen.findByText(/Δεν υπάρχει σύνδεση/)).toBeTruthy();
        expect(router.push).not.toHaveBeenCalled();
    });

    it("offers a new build, not one more, when the best lost lessons", async () => {
        serverRoutes({ [BUILD]: answer(200, { ...DONE, choices: { ...BUILT,
            best: { ...BEST, needsRebuild: true } } }) });
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText("Φτιάξε νέο πρόγραμμα")).toBeTruthy();
        expect(screen.queryByText("Κι άλλη εναλλακτική")).toBeNull();
    });

    it("offers a new build when only the alternative shown is out of date", async () => {
        serverRoutes({ [BUILD]: answer(200, { ...DONE, choices: { ...BUILT,
            alternatives: BUILT.alternatives.map((alternative) => ({ ...alternative,
                timetable: { ...alternative.timetable, changes: [
                    { reason: "OUTSIDE_WORK_HOURS", lessonIds: [9], studentIds: [] },
                ] } })) } }) });
        await renderSignedIn(<BuildScreen />);
        const alternative = await screen.findByRole("radio", { name: "Εναλλακτική 1" });
        expect(screen.queryByText("Φτιάξε νέο πρόγραμμα")).toBeNull();

        await fireEvent.press(alternative);

        expect(screen.getByText("Φτιάξε νέο πρόγραμμα")).toBeTruthy();
    });

    it("offers no more alternatives once there are none", async () => {
        serverRoutes({ [BUILD]: answer(200, { ...DONE, kind: "ANOTHER",
            noMoreAlternatives: true }) });
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText("Δεν βρέθηκε άλλη εναλλακτική.")).toBeTruthy();
        expect(screen.queryByText("Κι άλλη εναλλακτική")).toBeNull();
    });
});
