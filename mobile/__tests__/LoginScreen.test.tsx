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
const asked = (requestId: string) => answer(200, { requestId });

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
        const fake = serverAnswers(asked("first"), answer(200, { token: "the-token" }));
        await showLogin();

        await askForACode();
        await fireEvent.changeText(screen.getByLabelText("Κωδικός (8 ψηφία)"), "1234 5678");
        await fireEvent.press(screen.getByText("Σύνδεση"));

        expect(saveToken).toHaveBeenCalledWith("the-token");
        expect(sentBody(fake, 0)).toEqual({ email: EMAIL });
        expect(sentBody(fake, 1)).toEqual({ requestId: "first", code: "12345678" });
    });

    it("says that a wrong code does not work, and keeps nothing", async () => {
        serverAnswers(asked("first"), answer(401));
        await showLogin();

        await askForACode();
        await fireEvent.changeText(screen.getByLabelText("Κωδικός (8 ψηφία)"), "00000000");
        await fireEvent.press(screen.getByText("Σύνδεση"));

        expect(await screen.findByText(/Ο κωδικός δεν ισχύει/)).toBeTruthy();
        expect(saveToken).not.toHaveBeenCalled();
    });

    it("offers a new code only after a minute, which works with its own request", async () => {
        const fake = serverAnswers(asked("first"), asked("second"),
            answer(200, { token: "the-token" }));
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

        await fireEvent.changeText(screen.getByLabelText("Κωδικός (8 ψηφία)"), "12345678");
        await fireEvent.press(screen.getByText("Σύνδεση"));
        expect(sentBody(fake, 2)).toEqual({ requestId: "second", code: "12345678" });
    });

    it("empties the earlier digits, and says which code works after a lost answer", async () => {
        const fake = serverAnswers(asked("first"), asked("second"));
        fake.mockRejectedValueOnce(new TypeError("Network request failed"));
        await showLogin();
        await askForACode();
        await fireEvent.changeText(screen.getByLabelText("Κωδικός (8 ψηφία)"), "12345678");
        for (const text of [/Ζητήσαμε νέο κωδικό/, /Βάλε τον προηγούμενο/]) {
            await act(async () => {
                jest.advanceTimersByTime(RESEND_AFTER_MS);
            });
            await fireEvent.press(screen.getByText("Στείλε νέο κωδικό"));
            expect(await screen.findByText(text)).toBeTruthy();
        }

        expect(screen.getByLabelText("Κωδικός (8 ψηφία)").props.value).toBe("");
    });

    it("keeps the request it has when asking for a new code fails", async () => {
        const fake = serverAnswers(asked("first"), answer(500),
            answer(200, { token: "the-token" }));
        await showLogin();
        await askForACode();
        await act(async () => {
            jest.advanceTimersByTime(RESEND_AFTER_MS);
        });
        await fireEvent.press(screen.getByText("Στείλε νέο κωδικό"));
        expect(await screen.findByText(/δική μας πλευρά/)).toBeTruthy();

        await fireEvent.changeText(screen.getByLabelText("Κωδικός (8 ψηφία)"), "12345678");
        await fireEvent.press(screen.getByText("Σύνδεση"));
        expect(sentBody(fake, 2)).toEqual({ requestId: "first", code: "12345678" });
    });

    it("tells a missing connection apart from a wrong email", async () => {
        globalThis.fetch = jest.fn().mockRejectedValue(new TypeError("Network request failed"));
        await showLogin();

        await fireEvent.changeText(screen.getByLabelText("Email"), EMAIL);
        await fireEvent.press(screen.getByText("Στείλε μου κωδικό"));

        expect(await screen.findByText(/internet/)).toBeTruthy();
    });
});
