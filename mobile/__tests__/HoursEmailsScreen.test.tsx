import { fireEvent, screen } from "@testing-library/react-native";

import { HoursNews } from "../src/api/types";
import HoursEmailsScreen from "../src/screens/HoursEmailsScreen";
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

const NEWS = "GET /api/timetables/active/emails";
const SEND = "POST /api/timetables/active/emails";

const UNTOLD: HoursNews = {
    timetableId: 7,
    needsRebuild: false,
    toEmail: [{ id: 1, fullName: "Άννα", hasLessons: true },
        { id: 2, fullName: "Νίκος", hasLessons: false }],
    unconfirmed: [{ id: 3, fullName: "Ελένη", hasLessons: true }],
};
const TOLD: HoursNews = { ...UNTOLD, toEmail: [] };

describe("HoursEmailsScreen", () => {
    it("shows who gets an email and who does not, and sends to exactly those", async () => {
        const server = serverRoutes({
            [NEWS]: [answer(200, UNTOLD), answer(200, TOLD)], [SEND]: answer(202),
        });
        await renderSignedIn(<HoursEmailsScreen />);
        expect(await screen.findByText("Άννα")).toBeTruthy();
        expect(screen.getByText("Νίκος: δεν έχει πια μάθημα")).toBeTruthy();
        expect(screen.getByText("Ελένη")).toBeTruthy();
        expect(bodiesSentTo(server, SEND)).toEqual([]);

        await fireEvent.press(screen.getByText("Στείλε τις ώρες"));

        expect(await screen.findByText("Έγινε. Τα emails φεύγουν σε λίγο.")).toBeTruthy();
        expect(bodiesSentTo(server, SEND)).toEqual([{
            timetableId: 7, needsRebuild: false, studentIds: [1, 2],
        }]);
        expect(screen.queryByText("Στείλε τις ώρες")).toBeNull();
        expect(screen.getByText("Ελένη")).toBeTruthy();
    });

    it("promises nothing more than it knows when there is nobody to tell", async () => {
        serverRoutes({ [NEWS]: answer(200, { ...TOLD, unconfirmed: [] }) });
        await renderSignedIn(<HoursEmailsScreen />);

        expect(await screen.findByText(/Δεν μένει μαθητής να του στείλεις ώρες/)).toBeTruthy();
        expect(screen.queryByText("Στείλε τις ώρες")).toBeNull();
    });

    it("shows the new list when the students to tell changed meanwhile", async () => {
        serverRoutes({
            [NEWS]: [answer(200, UNTOLD),
                answer(200, { ...UNTOLD, toEmail: UNTOLD.toEmail.slice(0, 1) })],
            [SEND]: answer(409, { code: "CHANGED_MEANWHILE" }),
        });
        await renderSignedIn(<HoursEmailsScreen />);
        await fireEvent.press(await screen.findByText("Στείλε τις ώρες"));

        expect(await screen.findByText(/Κάτι άλλαξε στο μεταξύ/)).toBeTruthy();
        expect(screen.queryByText(/Νίκος/)).toBeNull();
        expect(screen.getByText("Στείλε τις ώρες")).toBeTruthy();
    });

    it("hides the old list after a lost answer until it is read again", async () => {
        serverRoutes({
            [NEWS]: [answer(200, UNTOLD), answer(500), answer(200, TOLD)], [SEND]: answer(500),
        });
        await renderSignedIn(<HoursEmailsScreen />);
        await fireEvent.press(await screen.findByText("Στείλε τις ώρες"));

        expect(await screen.findByText("Δοκίμασε ξανά")).toBeTruthy();
        expect(screen.queryByText("Στείλε τις ώρες")).toBeNull();
        expect(screen.queryByText(/δεν στάλθηκε/)).toBeNull();

        await fireEvent.press(screen.getByText("Δοκίμασε ξανά"));
        expect(await screen.findByText("Ελένη")).toBeTruthy();
        expect(screen.queryByText("Άννα")).toBeNull();
    });

    it("opens a student who has not confirmed the address", async () => {
        serverRoutes({ [NEWS]: answer(200, UNTOLD) });
        await renderSignedIn(<HoursEmailsScreen />);

        await fireEvent.press(await screen.findByText("Άνοιξε"));

        expect(router.push).toHaveBeenCalledWith(
            { pathname: "/students/[id]", params: { id: "3" } });
    });

    it("warns before sending a timetable that lost lessons", async () => {
        serverRoutes({ [NEWS]: answer(200, { ...UNTOLD, needsRebuild: true }) });
        await renderSignedIn(<HoursEmailsScreen />);

        expect(await screen.findByText(/Σβήστηκαν μαθητές ή μαθήματα/)).toBeTruthy();
    });

    it("leads to the choices when no timetable is in use", async () => {
        serverRoutes({});
        await renderSignedIn(<HoursEmailsScreen />);

        await fireEvent.press(await screen.findByText("Επιλογές προγράμματος"));

        expect(router.push).toHaveBeenCalledWith("/build");
    });
});
