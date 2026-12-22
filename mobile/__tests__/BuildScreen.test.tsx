import { act, fireEvent, screen } from "@testing-library/react-native";

import { BuildStatus, Timetable } from "../src/api/types";
import { POLL_MS } from "../src/api/useBuildStatus";
import BuildScreen from "../src/screens/BuildScreen";
import { lessonsByDay } from "../src/ui/TimetableView";
import { answer, serverRoutes } from "../testing/fakeFetch";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

const BUILD = "GET /api/timetables/build";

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
};

function status(state: BuildStatus["state"], best: Timetable | null,
    failure: BuildStatus["failure"] = null): BuildStatus {
    return {
        kind: "BUILD", state, failure, noMoreAlternatives: false,
        choices: best === null ? null : { best, alternatives: [], setAsideLocks: [] },
    };
}

/** Lets the app ask once more, as POLL_MS pass. */
async function aRoundLater() {
    await act(async () => {
        jest.advanceTimersByTime(POLL_MS);
    });
}

describe("lessonsByDay", () => {
    it("groups the lessons by day, Monday first, each day in order of time", () => {
        expect(lessonsByDay(BEST.lessons).map(([day, lessons]) =>
            [day, lessons.map((lesson) => lesson.id)]))
            .toEqual([["TUESDAY", [3, 1]], ["THURSDAY", [2]]]);
    });
});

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
        expect(fake).toHaveBeenCalledTimes(3);
    });

    it("stops asking when the screen goes away", async () => {
        const fake = serverRoutes({ [BUILD]: answer(200, status("RUNNING", null)) });
        await renderSignedIn(<BuildScreen />);
        await screen.findByText(/Φτιάχνεται το πρόγραμμα/);

        await act(async () => screen.unmount());
        await aRoundLater();
        await aRoundLater();

        expect(fake).toHaveBeenCalledTimes(1);
    });

    it("forgets what it showed when the server no longer knows the build", async () => {
        serverRoutes({
            [BUILD]: [answer(200, status("RUNNING", null)), answer(404, { code: "NOT_FOUND" })],
        });
        await renderSignedIn(<BuildScreen />);
        await screen.findByText(/Φτιάχνεται το πρόγραμμα/);

        await aRoundLater();

        expect(await screen.findByText("Δεν φτιάχνεται πρόγραμμα αυτή τη στιγμή.")).toBeTruthy();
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
        expect(screen.getByText("Το καλύτερο πρόγραμμα")).toBeTruthy();

        await fireEvent.press(screen.getByText("Φτιάξε πρόγραμμα"));

        expect(await screen.findByText(/Φτιάχνεται το πρόγραμμα/)).toBeTruthy();
        expect(fake.mock.calls.map(([, init]) => init.method)).toEqual(["GET", "POST", "GET"]);
    });

    it("offers to make one when the server knows of no build", async () => {
        serverRoutes({});
        await renderSignedIn(<BuildScreen />);

        expect(await screen.findByText("Δεν φτιάχνεται πρόγραμμα αυτή τη στιγμή.")).toBeTruthy();
        expect(screen.getByText("Φτιάξε πρόγραμμα")).toBeTruthy();
    });

    it("keeps asking after a network failure", async () => {
        globalThis.fetch = jest.fn()
            .mockRejectedValueOnce(new TypeError("Network request failed"))
            .mockResolvedValue(answer(200, status("DONE", BEST))) as unknown as typeof fetch;
        await renderSignedIn(<BuildScreen />);
        expect(await screen.findByText(/Δεν υπάρχει σύνδεση/)).toBeTruthy();

        await aRoundLater();

        expect(await screen.findByText("Το καλύτερο πρόγραμμα")).toBeTruthy();
        expect(screen.queryByText(/Δεν υπάρχει σύνδεση/)).toBeNull();
    });
});
