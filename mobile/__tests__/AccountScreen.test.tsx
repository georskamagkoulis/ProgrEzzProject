import { Alert } from "react-native";
import { act, fireEvent, screen } from "@testing-library/react-native";

import { deleteToken } from "../src/auth/tokenStore";
import AccountScreen from "../src/screens/AccountScreen";
import { answer, bodiesSentTo, serverRoutes } from "../testing/fakeFetch";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));

async function showAccount(routes: Parameters<typeof serverRoutes>[0] = {}) {
    const fake = serverRoutes(routes);
    await renderSignedIn(<AccountScreen />);
    await screen.findByText("Αποσύνδεση");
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

describe("AccountScreen", () => {
    afterEach(() => jest.useRealTimers());

    it("signs out of this phone even without internet", async () => {
        await showAccount();
        globalThis.fetch = jest.fn().mockRejectedValue(new TypeError("Network request failed"));

        await fireEvent.press(screen.getByText("Αποσύνδεση"));

        expect(deleteToken).toHaveBeenCalled();
    });

    it("signs out of this phone without waiting for the server", async () => {
        await showAccount();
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
        const fake = await showAccount({ "POST /api/logout/everywhere": answer(204) });

        await leaveEverywhere();

        expect(fake.mock.calls.map(([url]) => url))
            .toContain("https://api.test/api/logout/everywhere");
        expect(bodiesSentTo(fake, "POST /api/logout")).toEqual([]);
        expect(deleteToken).toHaveBeenCalled();
    });

    it("keeps the token and says so when signing out everywhere did not reach the server",
        async () => {
            await showAccount();
            globalThis.fetch = jest.fn().mockRejectedValue(new TypeError("Network failed"));

            await leaveEverywhere();

            expect(await screen.findByText(/Δεν έγινε η αποσύνδεση παντού/)).toBeTruthy();
            expect(deleteToken).not.toHaveBeenCalled();
        });
});
