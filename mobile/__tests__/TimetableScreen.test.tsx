import { fireEvent, screen } from "@testing-library/react-native";

import { Timetable } from "../src/api/types";
import TimetableScreen from "../src/screens/TimetableScreen";
import { answer, serverRoutes } from "../testing/fakeFetch";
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

const ACTIVE: Timetable = {
    id: 7,
    lessons: [{
        id: 3, day: "THURSDAY", start: "19:00:00", end: "20:00:00", subject: "Αρχαία",
        host: "Ελένη", region: "Γαλάτσι",
        students: [{ studentId: 3, fullName: "Ελένη", preferenceRank: 1 }],
    }],
    gaps: [],
    provenBest: true,
    needsRebuild: false,
    changes: [
        { reason: "STUDENTS_CHANGED", lessonIds: [], studentIds: [9, 10] },
        { reason: "SCHOOL_OVER_LESSON", lessonIds: [3], studentIds: [] },
    ],
    wishesNotKept: { regions: [], days: [] },
};

describe("TimetableScreen", () => {
    it("shows the timetable in use with what changed, and marks the lesson", async () => {
        serverRoutes({ "GET /api/timetables/active": answer(200, ACTIVE) });
        await renderSignedIn(<TimetableScreen />);

        expect(await screen.findByText("Άλλαξαν στοιχεία μετά το πρόγραμμα")).toBeTruthy();
        expect(screen.getByText(
            "2 μαθητές προστέθηκαν ή άλλαξαν τα στοιχεία τους μετά το πρόγραμμα.")).toBeTruthy();
        expect(screen.getByText("Το φροντιστήριο πέφτει πάνω σε 1 μάθημα.")).toBeTruthy();
        expect(screen.getByText("Άλλαξαν στοιχεία")).toBeTruthy();
        expect(screen.getByText("19:00–20:00 · Αρχαία")).toBeTruthy();
    });

    it("does not say it still holds when lessons are missing from it", async () => {
        serverRoutes({ "GET /api/timetables/active": answer(200, { ...ACTIVE,
            needsRebuild: true }) });
        await renderSignedIn(<TimetableScreen />);

        expect(await screen.findByText(/Σβήστηκαν μαθητές ή μαθήματα/)).toBeTruthy();
        expect(screen.getByText(/2 μαθητές προστέθηκαν/)).toBeTruthy();
        expect(screen.queryByText(/ισχύει όπως είναι/)).toBeNull();
    });

    it("names the wishes it does not keep", async () => {
        serverRoutes({ "GET /api/timetables/active": answer(200, { ...ACTIVE, wishesNotKept: {
            regions: [], days: [{ day: "THURSDAY", atMost: 0, lessonIds: [3] }],
        } }) });
        await renderSignedIn(<TimetableScreen />);

        expect(await screen.findByText("Πέμπτη: κανένα μάθημα")).toBeTruthy();
        expect(screen.getByText("Έχει 1 μάθημα.")).toBeTruthy();
    });

    it("shows no box when nothing changed", async () => {
        serverRoutes({ "GET /api/timetables/active": answer(200, { ...ACTIVE, changes: [] }) });
        await renderSignedIn(<TimetableScreen />);

        expect(await screen.findByText("19:00–20:00 · Αρχαία")).toBeTruthy();
        expect(screen.queryByText("Άλλαξαν στοιχεία μετά το πρόγραμμα")).toBeNull();
        expect(screen.queryByText("Άλλαξαν στοιχεία")).toBeNull();
    });

    it("leads to the choices when none is in use yet", async () => {
        serverRoutes({});
        await renderSignedIn(<TimetableScreen />);

        await fireEvent.press(await screen.findByText("Επιλογές προγράμματος"));

        expect(router.push).toHaveBeenCalledWith("/build");
    });
});
