import { fireEvent, screen } from "@testing-library/react-native";

import StudentsScreen from "../src/screens/StudentsScreen";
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

const ANNA = {
    id: 1, fullName: "Άννα", grade: "LYK_C", region: "Γαλάτσι", changedSinceTimetable: false,
    emailConfirmed: true, addedAt: "2026-12-24T16:05:00Z", fromForm: true, inTimetable: false,
};

describe("StudentsScreen", () => {
    it("points out only the students who did not confirm their email", async () => {
        serverRoutes({
            "GET /api/students": answer(200, [
                ANNA, { ...ANNA, id: 2, fullName: "Νίκος", emailConfirmed: false },
            ]),
        });
        await renderSignedIn(<StudentsScreen />);

        expect(await screen.findByText("Άννα, Γ΄ Λυκείου, Γαλάτσι")).toBeTruthy();
        expect(screen.getByText("Νίκος, Γ΄ Λυκείου, Γαλάτσι")).toBeTruthy();
        expect(screen.getAllByText("Δεν έχει επιβεβαιώσει το email του.")).toHaveLength(1);
    });

    it("leads to the form, also before there are any students", async () => {
        serverRoutes({ "GET /api/students": answer(200, []) });
        await renderSignedIn(<StudentsScreen />);

        await fireEvent.press(await screen.findByText("Φόρμα για μαθητές"));

        expect(router.push).toHaveBeenCalledWith("/form-link");
    });
});
