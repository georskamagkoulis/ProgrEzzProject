import { Alert } from "react-native";
import { act, fireEvent, screen } from "@testing-library/react-native";

import { Readiness } from "../src/api/types";
import { deleteToken } from "../src/auth/tokenStore";
import { missingItems } from "../src/missing";
import HomeScreen from "../src/screens/HomeScreen";
import { answer, bodiesSentTo, serverRoutes } from "../testing/fakeFetch";
import { router } from "../testing/router";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

const PROFILE = { displayName: "Μαρία", email: "maria@example.gr" };

const READY: Readiness = {
    weekMissing: false, durationsMissing: false, schoolRegionMissing: false,
    preferences: [], missingTravelTimes: [],
};

async function showHome(routes: Parameters<typeof serverRoutes>[0] = {}) {
    const fake = serverRoutes({
        "GET /api/me": answer(200, PROFILE),
        "GET /api/readiness": answer(200, READY),
        "GET /api/emails/unsent": answer(200, []),
        ...routes,
    });
    await renderSignedIn(<HomeScreen />);
    await screen.findByText("Καλώς ήρθες, Μαρία");
    return fake;
}

/** Presses "sign out everywhere" and then the confirming button of the dialog. */
async function leaveEverywhere() {
    const alert = jest.spyOn(Alert, "alert").mockImplementation(() => undefined);
    await fireEvent.press(screen.getByText("Αποσύνδεση από όλες τις συσκευές"));
    const buttons = alert.mock.calls[0]?.[2] ?? [];
    await act(async () => {
        buttons.find((button) => button.style === "destructive")?.onPress?.();
    });
}

describe("missingItems", () => {
    it("says each gap in words and where to fix it", () => {
        const items = missingItems({
            ...READY,
            weekMissing: true,
            missingTravelTimes: [
                { region: "Γαλάτσι", otherRegion: "Νέο Ηράκλειο" },
                { region: "Γαλάτσι", otherRegion: "Παγκράτι" },
            ],
            preferences: [{
                studentId: 7, fullName: "Άννα", priority: 2, reason: "OUTSIDE_OFFERED_HOURS",
                window: { day: "TUESDAY", start: "21:00:00", end: "22:00:00" },
            }],
        });

        expect(items.map((item) => item.text)).toEqual([
            "Δεν έχεις βάλει τις ώρες που κάνεις ιδιαίτερα.",
            "Λείπουν 2 χρόνοι μετακίνησης, όπως από Γαλάτσι έως Νέο Ηράκλειο.",
            "Άννα: η 2η ώρα (Τρίτη 21:00–22:00). Είναι έξω από τις ώρες που κάνεις ιδιαίτερα.",
        ]);
        expect(items[2]?.href).toEqual({ pathname: "/students/[id]", params: { id: "7" } });
    });

    it("finds nothing missing in a ready report", () => {
        expect(missingItems(READY)).toEqual([]);
    });
});

describe("HomeScreen", () => {
    afterEach(() => jest.useRealTimers());

    it("opens the screen that fixes what is missing", async () => {
        await showHome({ "GET /api/readiness": answer(200, { ...READY, durationsMissing: true }) });

        await fireEvent.press(await screen.findByLabelText(
            "Διόρθωσε: Δεν έχεις βάλει πόσο κρατά ένα μάθημα."));

        expect(router.push).toHaveBeenCalledWith("/durations");
    });

    it("starts the timetable and shows how it goes on its own screen", async () => {
        const fake = await showHome({
            "POST /api/timetables/build": answer(202, { kind: "BUILD", state: "QUEUED",
                choices: null, noMoreAlternatives: false, failure: null }),
        });

        await fireEvent.press(await screen.findByText("Φτιάξε πρόγραμμα"));

        expect(fake.mock.calls.filter(([, init]) => init.method === "POST")).toHaveLength(1);
        expect(router.push).toHaveBeenCalledWith("/build");
    });

    it("leads to the timetable in use, and says when its data changed", async () => {
        await showHome({ "GET /api/timetables/active": answer(200, {
            id: 7, lessons: [], gaps: [], provenBest: true, needsRebuild: true, changes: [],
        }) });

        await fireEvent.press(await screen.findByText("Το πρόγραμμά μου"));

        expect(router.push).toHaveBeenCalledWith("/timetable");
        expect(screen.getByText("Άλλαξαν στοιχεία μετά το πρόγραμμά σου.")).toBeTruthy();
        expect(screen.getByText("Φτιάξε νέο πρόγραμμα")).toBeTruthy();
    });

    it("tells when the timetable in use could not be read", async () => {
        await showHome({ "GET /api/timetables/active": answer(500, { code: "SERVER_ERROR" }) });

        expect(await screen.findByText(/δική μας πλευρά/)).toBeTruthy();
    });

    it("keeps the timetable button off while something is missing", async () => {
        await showHome({ "GET /api/readiness": answer(200, { ...READY, weekMissing: true }) });
        await screen.findByText("Δεν έχεις βάλει τις ώρες που κάνεις ιδιαίτερα.");

        expect(screen.getByRole("button", { name: "Φτιάξε πρόγραμμα" }))
            .toBeDisabled();
    });

    it("says data is missing when the server finds a gap first", async () => {
        await showHome({
            "POST /api/timetables/build": answer(409, { code: "NOT_READY" }),
        });

        await fireEvent.press(await screen.findByText("Φτιάξε πρόγραμμα"));

        expect(await screen.findByText(/Λείπουν στοιχεία για το πρόγραμμα/)).toBeTruthy();
        expect(router.push).not.toHaveBeenCalledWith("/build");
    });

    it("signs out of this phone even without internet", async () => {
        await showHome();
        globalThis.fetch = jest.fn().mockRejectedValue(new TypeError("Network request failed"));

        await fireEvent.press(screen.getByText("Αποσύνδεση"));

        expect(deleteToken).toHaveBeenCalled();
    });

    it("signs out of this phone without waiting for the server", async () => {
        await showHome();
        // The request waits for its time limit, which must not outlive the test.
        jest.useFakeTimers();
        const silent = jest.fn(() => new Promise(() => undefined));
        globalThis.fetch = silent as unknown as typeof fetch;

        await fireEvent.press(screen.getByText("Αποσύνδεση"));

        expect(silent).toHaveBeenCalledWith("https://api.test/api/logout",
            expect.objectContaining({
                headers: expect.objectContaining({ Authorization: "Bearer the-token" }),
            }));
        expect(deleteToken).toHaveBeenCalled();
        expect(screen.queryByText("Αποσύνδεση")).toBeNull();
    });

    it("signs out everywhere through the server, then forgets the token", async () => {
        const fake = await showHome({ "POST /api/logout/everywhere": answer(204) });

        await leaveEverywhere();

        expect(fake.mock.calls.map(([url]) => url))
            .toContain("https://api.test/api/logout/everywhere");
        expect(bodiesSentTo(fake, "POST /api/logout")).toEqual([]);
        expect(deleteToken).toHaveBeenCalled();
    });

    it("keeps the token and says so when signing out everywhere did not reach the server",
        async () => {
            await showHome();
            globalThis.fetch = jest.fn().mockRejectedValue(new TypeError("Network failed"));

            await leaveEverywhere();

            expect(await screen.findByText(/Δεν έγινε η αποσύνδεση παντού/)).toBeTruthy();
            expect(deleteToken).not.toHaveBeenCalled();
        });

    it("shows which emails did not leave, and opens where to send them", async () => {
        const email = { studentId: 7, fullName: "Άννα", kind: "WEEK_CHANGES",
            weekStart: "2026-09-07", givenUp: true };
        await showHome({ "GET /api/emails/unsent": answer(200, [email,
            { ...email, studentId: 8, fullName: "Νίκος", kind: "WEEKLY_HOURS", weekStart: null,
                givenUp: false }]) });

        expect(await screen.findByText("Emails που μάλλον δεν έφτασαν")).toBeTruthy();
        expect(screen.getByText("Άννα: οι αλλαγές για την εβδομάδα 7/9 – 13/9")).toBeTruthy();
        expect(screen.getByText("Emails που καθυστερούν")).toBeTruthy();
        expect(screen.getByText("Νίκος: οι ώρες του προγράμματος")).toBeTruthy();

        await fireEvent.press(screen.getAllByText("Άνοιξε")[0]!);
        expect(router.push).toHaveBeenLastCalledWith("/week-emails");
        await fireEvent.press(screen.getAllByText("Άνοιξε")[1]!);
        expect(router.push).toHaveBeenLastCalledWith("/hours-emails");
    });

    it("says nothing of emails while all of them leave", async () => {
        await showHome();

        expect(screen.queryByText(/^Emails/)).toBeNull();
    });

    it("tells when the profile could not be read", async () => {
        serverRoutes({
            "GET /api/me": answer(500, { code: "SERVER_ERROR" }),
            "GET /api/readiness": answer(200, READY),
        });

        await renderSignedIn(<HomeScreen />);

        expect(await screen.findByText(/δική μας πλευρά/)).toBeTruthy();
    });
});
