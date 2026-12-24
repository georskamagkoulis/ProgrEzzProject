import { fireEvent, screen } from "@testing-library/react-native";

import { WeekNews } from "../src/api/types";
import WeekEmailsScreen from "../src/screens/WeekEmailsScreen";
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

const NEWS = "GET /api/emails/weeks";
const SEND = "POST /api/emails/weeks";

const FIRST: WeekNews = {
    weekStart: "2026-09-07",
    toEmail: [{ id: 1, fullName: "Άννα", hasChanges: true },
        { id: 2, fullName: "Νίκος", hasChanges: false }],
    unconfirmed: [{ id: 3, fullName: "Ελένη", hasChanges: true }],
};
const SECOND: WeekNews = {
    weekStart: "2026-09-14",
    toEmail: [{ id: 1, fullName: "Άννα", hasChanges: true }],
    unconfirmed: [],
};
const SEND_FIRST = { name: "Στείλε τις αλλαγές για την εβδομάδα 7/9 – 13/9" };
const SEND_SECOND = { name: "Στείλε τις αλλαγές για την εβδομάδα 14/9 – 20/9" };

describe("WeekEmailsScreen", () => {
    it("sends one week, to exactly those shown, and leaves the other", async () => {
        const server = serverRoutes({
            [NEWS]: [answer(200, [FIRST, SECOND]), answer(200, [FIRST])], [SEND]: answer(202),
        });
        await renderSignedIn(<WeekEmailsScreen />);
        expect(await screen.findByText("Νίκος: οι αλλαγές δεν ισχύουν πια")).toBeTruthy();
        expect(bodiesSentTo(server, SEND)).toEqual([]);

        await fireEvent.press(screen.getByRole("button", SEND_SECOND));

        expect(await screen.findByText("Έγινε. Τα emails φεύγουν σε λίγο.")).toBeTruthy();
        expect(bodiesSentTo(server, SEND)).toEqual([
            { weekStart: "2026-09-14", studentIds: [1] },
        ]);
        expect(screen.queryByRole("button", SEND_SECOND)).toBeNull();
        expect(screen.getByRole("button", SEND_FIRST)).toBeTruthy();
    });

    it("has no button for a week that only unconfirmed students do not know", async () => {
        serverRoutes({ [NEWS]: answer(200, [{ ...FIRST, toEmail: [] }]) });
        await renderSignedIn(<WeekEmailsScreen />);

        await fireEvent.press(await screen.findByText("Άνοιξε"));

        expect(router.push).toHaveBeenCalledWith(
            { pathname: "/students/[id]", params: { id: "3" } });
        expect(screen.queryByRole("button", SEND_FIRST)).toBeNull();
    });

    it("hides the old list after a lost answer until it is read again", async () => {
        serverRoutes({
            [NEWS]: [answer(200, [SECOND]), answer(500), answer(200, [])], [SEND]: answer(500),
        });
        await renderSignedIn(<WeekEmailsScreen />);
        await fireEvent.press(await screen.findByRole("button", SEND_SECOND));

        await fireEvent.press(await screen.findByText("Δοκίμασε ξανά"));

        expect(await screen.findByText(/Δεν μένει αλλαγή εβδομάδας/)).toBeTruthy();
    });
});
