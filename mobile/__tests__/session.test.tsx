import { Text } from "react-native";
import { act, render, screen } from "@testing-library/react-native";

import { SessionProvider, useSession } from "../src/auth/session";
import { deleteToken, loadToken, saveToken } from "../src/auth/tokenStore";
import { answer, serverAnswers } from "../testing/fakeFetch";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));

type Session = ReturnType<typeof useSession>;

/** Renders the provider and hands out the session, as a screen would see it. */
async function startWith(saved: string | null | Error): Promise<() => Session> {
    if (saved instanceof Error) {
        jest.mocked(loadToken).mockRejectedValue(saved);
    } else {
        jest.mocked(loadToken).mockResolvedValue(saved);
    }
    jest.mocked(saveToken).mockResolvedValue();
    jest.mocked(deleteToken).mockResolvedValue();
    let latest: Session | undefined;
    function Probe() {
        latest = useSession();
        return <Text>{latest.loading ? "loading" : String(latest.signedIn)}</Text>;
    }
    await render(<SessionProvider><Probe /></SessionProvider>);
    await screen.findByText(/true|false/);
    return () => {
        if (latest === undefined) {
            throw new Error("Not rendered");
        }
        return latest;
    };
}

describe("SessionProvider", () => {
    it("starts signed in with the token saved on the phone", async () => {
        await startWith("saved");

        expect(screen.getByText("true")).toBeTruthy();
    });

    it("asks to sign in when the Keychain cannot be read", async () => {
        await startWith(new Error("Keychain locked"));

        expect(screen.getByText("false")).toBeTruthy();
    });

    it("forgets the token when the server no longer knows it", async () => {
        const session = await startWith("expired");
        serverAnswers(answer(401));

        await act(async () => {
            await expect(session().call("GET", "/api/me")).rejects.toMatchObject({ status: 401 });
        });

        expect(deleteToken).toHaveBeenCalled();
        expect(screen.getByText("false")).toBeTruthy();
    });

    it("keeps the token after other failures", async () => {
        const session = await startWith("saved");
        serverAnswers(answer(500, { code: "SERVER_ERROR" }));

        await act(async () => {
            await expect(session().call("GET", "/api/me")).rejects.toMatchObject({ status: 500 });
        });

        expect(deleteToken).not.toHaveBeenCalled();
        expect(screen.getByText("true")).toBeTruthy();
    });

    it("does not let a late 401 for an old token sign out a newer one", async () => {
        const session = await startWith("old");
        let answerLate: (value: unknown) => void = () => undefined;
        globalThis.fetch = jest.fn(() => new Promise((resolve) => {
            answerLate = resolve;
        })) as unknown as typeof fetch;
        const pending = session().call("GET", "/api/me");

        await act(async () => {
            await session().signIn("new");
        });
        await act(async () => {
            answerLate(answer(401));
            await expect(pending).rejects.toMatchObject({ status: 401 });
        });

        expect(deleteToken).not.toHaveBeenCalled();
        expect(screen.getByText("true")).toBeTruthy();
    });
});
