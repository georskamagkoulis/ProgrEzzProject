import { fireEvent, screen } from "@testing-library/react-native";

import { Readiness } from "../src/api/types";
import { missingItems } from "../src/missing";
import ScheduleScreen from "../src/screens/ScheduleScreen";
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

const READY: Readiness = {
    weekMissing: false, durationsMissing: false, schoolRegionMissing: false, regionsMissing: false,
    preferences: [], missingTravelTimes: [],
};

async function showSchedule(routes: Parameters<typeof serverRoutes>[0] = {}) {
    const fake = serverRoutes({ "GET /api/readiness": answer(200, READY), ...routes });
    await renderSignedIn(<ScheduleScreen />);
    return fake;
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

describe("ScheduleScreen", () => {
    it("opens the screen that fixes what is missing", async () => {
        await showSchedule({ "GET /api/readiness": answer(200, { ...READY, durationsMissing: true }) });

        await fireEvent.press(await screen.findByLabelText(
            "Διόρθωσε: Δεν έχεις βάλει πόσο κρατά ένα μάθημα."));

        expect(router.push).toHaveBeenCalledWith("/durations");
    });

    it("starts the timetable and shows how it goes on its own screen", async () => {
        const fake = await showSchedule({
            "POST /api/timetables/build": answer(202, { kind: "BUILD", state: "QUEUED",
                choices: null, noMoreAlternatives: false, failure: null }),
        });

        await fireEvent.press(await screen.findByText("Φτιάξε πρόγραμμα"));

        expect(fake.mock.calls.filter(([, init]) => init.method === "POST")).toHaveLength(1);
        expect(router.push).toHaveBeenCalledWith("/build");
    });

    it("leads to the timetable in use, and says when its data changed", async () => {
        await showSchedule({ "GET /api/timetables/active": answer(200, {
            id: 7, lessons: [], gaps: [], provenBest: true, needsRebuild: true, changes: [],
            wishesNotKept: { regions: [], days: [] },
        }) });

        await fireEvent.press(await screen.findByText("Το πρόγραμμά μου"));

        expect(router.push).toHaveBeenCalledWith("/timetable");
        expect(screen.getByText("Άλλαξαν στοιχεία μετά το πρόγραμμά σου.")).toBeTruthy();
        expect(screen.getByText("Φτιάξε νέο πρόγραμμα")).toBeTruthy();
    });

    it("offers no build until it knows of the timetable in use, and tries again", async () => {
        await showSchedule({ "GET /api/timetables/active": [
            answer(500, { code: "SERVER_ERROR" }), answer(200, {
                id: 7, lessons: [], gaps: [], provenBest: true, needsRebuild: false, changes: [],
                wishesNotKept: { regions: [], days: [] },
            })] });

        expect(await screen.findByText(/δική μας πλευρά/)).toBeTruthy();
        expect(screen.queryByText("Φτιάξε πρόγραμμα")).toBeNull();

        await fireEvent.press(screen.getByText("Δοκίμασε ξανά"));
        expect(await screen.findByText("Το πρόγραμμά μου")).toBeTruthy();
    });

    it("keeps the timetable button off while something is missing", async () => {
        await showSchedule({ "GET /api/readiness": answer(200, { ...READY, weekMissing: true }) });
        await screen.findByText("Δεν έχεις βάλει τις ώρες που κάνεις ιδιαίτερα.");

        expect(screen.getByRole("button", { name: "Φτιάξε πρόγραμμα" }))
            .toBeDisabled();
    });

    it("says data is missing when the server finds a gap first", async () => {
        await showSchedule({
            "POST /api/timetables/build": answer(409, { code: "NOT_READY" }),
        });

        await fireEvent.press(await screen.findByText("Φτιάξε πρόγραμμα"));

        expect(await screen.findByText(/Λείπουν στοιχεία για το πρόγραμμα/)).toBeTruthy();
        expect(router.push).not.toHaveBeenCalledWith("/build");
    });
});
