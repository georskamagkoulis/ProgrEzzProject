import { act, fireEvent, render, screen } from "@testing-library/react-native";

import { SessionProvider } from "../src/auth/session";
import { deleteToken, loadToken, saveToken } from "../src/auth/tokenStore";
import LoginScreen, { RESEND_AFTER_MS } from "../src/screens/LoginScreen";
import { answer, sentBody, serverAnswers } from "../testing/fakeFetch";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));

const EMAIL = "maria@example.gr";

async function showLogin() {
    jest.mocked(loadToken).mockResolvedValue(null);
    jest.mocked(saveToken).mockResolvedValue();
    jest.mocked(deleteToken).mockResolvedValue();
    await render(<SessionProvider><LoginScreen /></SessionProvider>);
}

async function askForACode() {
    await fireEvent.changeText(screen.getByLabelText("Email"), ` ${EMAIL} `);
    await fireEvent.press(screen.getByText("Στείλε μου κωδικό"));
    await screen.findByText("Ο κωδικός σου");
}

describe("LoginScreen", () => {
    beforeEach(() => jest.useFakeTimers());
    afterEach(() => jest.useRealTimers());

    it("signs in with the code from the email and keeps the token in secure storage", async () => {
        const fake = serverAnswers(answer(202), answer(200, { token: "the-token" }));
        await showLogin();

        await askForACode();
        await fireEvent.changeText(screen.getByLabelText("Κωδικός (8 ψηφία)"), "1234 5678");
        await fireEvent.press(screen.getByText("Σύνδεση"));

        expect(saveToken).toHaveBeenCalledWith("the-token");
        expect(sentBody(fake, 0)).toEqual({ email: EMAIL });
        expect(sentBody(fake, 1)).toEqual({ email: EMAIL, code: "12345678" });
    });

    it("says that a wrong code does not work, and keeps nothing", async () => {
        serverAnswers(answer(202), answer(401));
        await showLogin();

        await askForACode();
        await fireEvent.changeText(screen.getByLabelText("Κωδικός (8 ψηφία)"), "00000000");
        await fireEvent.press(screen.getByText("Σύνδεση"));

        expect(await screen.findByText(/Ο κωδικός δεν ισχύει/)).toBeTruthy();
        expect(saveToken).not.toHaveBeenCalled();
    });

    it("offers a new code only after a minute, as often as the server sends one", async () => {
        const fake = serverAnswers(answer(202), answer(202));
        await showLogin();
        await askForACode();

        await fireEvent.press(screen.getByText("Νέος κωδικός σε ένα λεπτό"));
        expect(fake).toHaveBeenCalledTimes(1);

        await act(async () => {
            jest.advanceTimersByTime(RESEND_AFTER_MS);
        });
        await fireEvent.press(screen.getByText("Στείλε νέο κωδικό"));

        expect(fake).toHaveBeenCalledTimes(2);
        expect(await screen.findByText(/Ζητήσαμε νέο κωδικό/)).toBeTruthy();
    });

    it("tells a missing connection apart from a wrong email", async () => {
        globalThis.fetch = jest.fn().mockRejectedValue(new TypeError("Network request failed"));
        await showLogin();

        await fireEvent.changeText(screen.getByLabelText("Email"), EMAIL);
        await fireEvent.press(screen.getByText("Στείλε μου κωδικό"));

        expect(await screen.findByText(/internet/)).toBeTruthy();
    });
});
