import { Alert } from "react-native";
import { act, fireEvent, render, screen } from "@testing-library/react-native";

import { SessionProvider, useSession } from "../src/auth/session";
import { deleteToken, loadToken } from "../src/auth/tokenStore";
import HomeScreen from "../src/screens/HomeScreen";
import { answer, serverAnswers } from "../testing/fakeFetch";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));

/** As app/_layout.tsx does: the screen appears only once the token has been read. */
function SignedInHome() {
    return useSession().signedIn ? <HomeScreen /> : null;
}

const PROFILE = { displayName: "Μαρία", email: "maria@example.gr" };

async function showHome(...answers: ReturnType<typeof answer>[]) {
    jest.mocked(loadToken).mockResolvedValue("the-token");
    jest.mocked(deleteToken).mockResolvedValue();
    const fake = serverAnswers(answer(200, PROFILE), ...answers);
    await render(<SessionProvider><SignedInHome /></SessionProvider>);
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

describe("HomeScreen", () => {
    it("signs out of this phone even without internet", async () => {
        await showHome();
        globalThis.fetch = jest.fn().mockRejectedValue(new TypeError("Network request failed"));

        await fireEvent.press(screen.getByText("Αποσύνδεση"));

        expect(deleteToken).toHaveBeenCalled();
    });

    it("signs out everywhere through the server, then forgets the token", async () => {
        const fake = await showHome(answer(204));

        await leaveEverywhere();

        expect(fake.mock.calls[1]?.[0]).toBe("https://api.test/api/logout/everywhere");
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

    it("tells when the profile could not be read", async () => {
        jest.mocked(loadToken).mockResolvedValue("the-token");
        serverAnswers(answer(500, { code: "SERVER_ERROR" }));

        await render(<SessionProvider><SignedInHome /></SessionProvider>);

        expect(await screen.findByText(/δική μας πλευρά/)).toBeTruthy();
    });
});
