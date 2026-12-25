import { Alert, Share } from "react-native";
import { act, fireEvent, screen } from "@testing-library/react-native";

import FormLinkScreen from "../src/screens/FormLinkScreen";
import { answer } from "../testing/fakeFetch";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

const OLD = answer(200, { token: "old", open: true });
const SHARE = "Στείλε το link στους μαθητές";

type Answer = ReturnType<typeof answer> | "lost";

/**
 * The form is read as forms says, in turn, and then as the last one; "lost" is no answer. So is
 * every change, unless changed says otherwise.
 */
async function showForm(forms: Answer[], changed: () => Promise<Answer> = async () => "lost") {
    const read = [...forms];
    const fake = jest.fn(async (_url: string, init: { method: string }) => {
        const next = init.method !== "GET" ? await changed()
            : read.length > 1 ? read.shift() : read[0];
        if (next === undefined || next === "lost") {
            throw new TypeError("Network request failed");
        }
        return next;
    });
    globalThis.fetch = fake as unknown as typeof fetch;
    await renderSignedIn(<FormLinkScreen />);
    await screen.findByText(SHARE);
    return fake;
}

async function renew() {
    const alert = jest.spyOn(Alert, "alert").mockImplementation(() => undefined);
    await fireEvent.press(screen.getByText("Νέο link"));
    await act(async () => {
        alert.mock.calls.at(-1)?.[2]?.find((button) => button.text === "Νέο link")?.onPress?.();
    });
}

async function sharedMessage() {
    const share = jest.spyOn(Share, "share")
        .mockResolvedValue({ action: "sharedAction", activityType: undefined });
    await fireEvent.press(screen.getByText(SHARE));
    return share.mock.calls.at(-1)?.[0];
}

describe("FormLinkScreen", () => {
    it("shares the new link although the answer that brought it was lost", async () => {
        await showForm([OLD, answer(200, { token: "new", open: true })]);

        await renew();

        expect(await screen.findByText(/Έτοιμο το νέο link/)).toBeTruthy();
        expect(await sharedMessage())
            .toEqual({ message: expect.stringContaining("/form#new") as string });
    });

    it("offers no link until it knows which one works", async () => {
        await showForm([OLD, "lost", answer(200, { token: "new", open: true })]);

        await renew();

        expect(await screen.findByText(/Δεν ξέρω αν έγινε η αλλαγή/)).toBeTruthy();
        expect(screen.queryByText(SHARE)).toBeNull();

        await fireEvent.press(screen.getByText("Δοκίμασε ξανά"));

        expect(await screen.findByText(/Έτοιμο το νέο link/)).toBeTruthy();
        expect(screen.getByText(SHARE)).toBeTruthy();
    });

    it("says that the change does not seem made when the link is still the old one", async () => {
        await showForm([OLD]);

        await renew();

        expect(await screen.findByText("Η αλλαγή δεν φαίνεται να έγινε. Δοκίμασε ξανά.")).toBeTruthy();
        expect(await sharedMessage())
            .toEqual({ message: expect.stringContaining("/form#old") as string });
    });

    it("finds that the form closed although the answer was lost", async () => {
        await showForm([OLD, answer(200, { token: "old", open: false })]);

        await fireEvent.press(screen.getByText("Κλείσε τη φόρμα"));

        expect(await screen.findByText("Η φόρμα έκλεισε.")).toBeTruthy();
        expect(screen.queryByText(SHARE)).toBeNull();
    });

    it("sends the link that works now, even if it changed after the screen opened", async () => {
        await showForm([OLD, answer(200, { token: "new", open: true })]);

        expect(await sharedMessage())
            .toEqual({ message: expect.stringContaining("/form#new") as string });
    });

    it("sends no link when it cannot tell which one works", async () => {
        await showForm([OLD, "lost"]);

        expect(await sharedMessage()).toBeUndefined();
        expect(await screen.findByText(/Δεν υπάρχει σύνδεση/)).toBeTruthy();
    });

    it("does one thing at a time: no sending and no second change meanwhile", async () => {
        let finish: (sent: Answer) => void = () => undefined;
        const fake = await showForm([OLD], () => new Promise((resolve) => {
            finish = resolve;
        }));

        await renew();
        await renew();
        expect(await sharedMessage()).toBeUndefined();
        await act(async () => finish(answer(200, { token: "new", open: true })));

        expect(await screen.findByText(/Έτοιμο το νέο link/)).toBeTruthy();
        expect(fake.mock.calls.filter(([, init]) => init.method === "POST")).toHaveLength(1);
    });

    it("says why the server refused, when it did", async () => {
        await showForm([OLD], async () =>
            answer(429, { code: "TOO_MANY_REQUESTS" }, { "Retry-After": "60" }));

        await renew();

        expect(await screen.findByText(/Έγιναν πολλές προσπάθειες/)).toBeTruthy();
    });
});
