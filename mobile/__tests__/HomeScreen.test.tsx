import { fireEvent, screen } from "@testing-library/react-native";

import { Readiness } from "../src/api/types";
import HomeScreen from "../src/screens/HomeScreen";
import { answer, serverRoutes } from "../testing/fakeFetch";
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
    weekMissing: false, durationsMissing: false, schoolRegionMissing: false, regionsMissing: false,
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

const TIMETABLE = {
    id: 7, lessons: [], gaps: [], provenBest: true, needsRebuild: false, changes: [],
    wishesNotKept: { regions: [], days: [] },
};

describe("HomeScreen", () => {
    it("shows only four cards, each opening its own screen", async () => {
        await showHome();

        expect(screen.getAllByRole("button")).toHaveLength(4);
        for (const [title, path] of [["Πρόγραμμα", "/schedule"], ["Μαθητές", "/students"],
            ["Ώρες και μαθήματα", "/setup"], ["Λογαριασμός", "/account"]] as const) {
            await fireEvent.press(screen.getByText(title));
            expect(router.push).toHaveBeenLastCalledWith(path);
        }
    });

    it("says on the timetable's card how much is missing", async () => {
        await showHome({ "GET /api/readiness": answer(200,
            { ...READY, weekMissing: true, durationsMissing: true }) });

        expect(await screen.findByText("Λείπουν 2 στοιχεία για να φτιαχτεί")).toBeTruthy();
    });

    it("says what is missing for a new timetable next to the one in use", async () => {
        await showHome({ "GET /api/timetables/active": answer(200, TIMETABLE),
            "GET /api/readiness": answer(200, { ...READY, weekMissing: true }) });

        expect(await screen.findByText("Λείπει 1 στοιχείο για νέο πρόγραμμα")).toBeTruthy();
    });

    it("says to make a timetable only once the server said there is none", async () => {
        await showHome();

        expect(await screen.findByText("Φτιάξε το και διάλεξε")).toBeTruthy();
    });

    it("says on the timetable's card that the data changed since", async () => {
        await showHome({ "GET /api/timetables/active":
            answer(200, { ...TIMETABLE, needsRebuild: true }) });

        expect(await screen.findByText("Άλλαξαν στοιχεία μετά το πρόγραμμά σου")).toBeTruthy();
    });

    it("says what the timetable's card has once there is a timetable", async () => {
        await showHome({ "GET /api/timetables/active": answer(200, TIMETABLE) });

        expect(await screen.findByText("Οι ώρες σου, ακυρώσεις, νέο πρόγραμμα")).toBeTruthy();
    });

    it("tells when the timetable in use could not be read", async () => {
        await showHome({ "GET /api/timetables/active": answer(500, { code: "SERVER_ERROR" }) });

        expect(await screen.findByText(/δική μας πλευρά/)).toBeTruthy();
        expect(screen.queryByText("Φτιάξε το και διάλεξε")).toBeNull();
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
