import { fireEvent, screen } from "@testing-library/react-native";

import SubjectsScreen from "../src/screens/SubjectsScreen";
import { answer, serverRoutes } from "../testing/fakeFetch";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

describe("SubjectsScreen", () => {
    it("says that there is no room for another subject", async () => {
        serverRoutes({
            "GET /api/subjects": answer(200, [{ id: 1, name: "Αρχαία" }]),
            "POST /api/subjects": answer(400, {
                code: "INVALID_DATA", problems: [{ field: "subjects", code: "TOO_LONG" }],
            }),
        });
        await renderSignedIn(<SubjectsScreen />);

        await fireEvent.changeText(await screen.findByLabelText("Όνομα μαθήματος"), "Φυσική");
        await fireEvent.press(screen.getByText("Πρόσθεσε"));

        expect(await screen.findByText(/Έφτασες τα 30 μαθήματα/)).toBeTruthy();
        // The message is there: not also "see the messages above".
        expect(screen.queryByText(/Δες τα μηνύματα/)).toBeNull();
    });
});
