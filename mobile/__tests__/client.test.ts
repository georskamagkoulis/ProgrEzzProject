import { ApiError, request, TIMEOUT_MS } from "../src/api/client";
import { answer, serverAnswers } from "../testing/fakeFetch";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));

async function failure(promise: Promise<unknown>): Promise<ApiError> {
    try {
        await promise;
    } catch (error) {
        if (error instanceof ApiError) {
            return error;
        }
    }
    throw new Error("No ApiError");
}

describe("request", () => {
    it("sends the token in the header only, never in the address", async () => {
        const fake = serverAnswers(answer(200, { displayName: "Μαρία" }));

        const profile = await request("GET", "/api/me", { token: "secret" });

        expect(profile).toEqual({ displayName: "Μαρία" });
        const [url, init] = fake.mock.calls[0];
        expect(url).toBe("https://api.test/api/me");
        expect(init.headers.Authorization).toBe("Bearer secret");
    });

    it("gives nothing back for an answer without a body", async () => {
        serverAnswers(answer(204));

        await expect(request("POST", "/api/logout", { token: "secret" })).resolves.toBeUndefined();
    });

    it("tells a refusal without a body, such as 401", async () => {
        serverAnswers(answer(401));

        const error = await failure(request("GET", "/api/me"));

        expect(error.signedOut).toBe(true);
        expect(error.body).toEqual({});
    });

    it("keeps the code, the problems and how long to wait", async () => {
        serverAnswers(answer(429, { code: "TOO_MANY_REQUESTS" }, { "Retry-After": "120" }));

        const error = await failure(request("POST", "/api/login/code", { body: {} }));

        expect(error.status).toBe(429);
        expect(error.body.code).toBe("TOO_MANY_REQUESTS");
        expect(error.retryAfter).toBe(120);
    });

    it("gives up on a server that never answers", async () => {
        jest.useFakeTimers();
        try {
            const fake = jest.fn((_url: string, _init: RequestInit) => new Promise(() => undefined));
            globalThis.fetch = fake as unknown as typeof fetch;
            const error = failure(request("GET", "/api/me"));

            jest.advanceTimersByTime(TIMEOUT_MS);

            expect((await error).status).toBe(0);
            expect(fake.mock.calls[0]?.[1].signal?.aborted).toBe(true);
        } finally {
            jest.useRealTimers();
        }
    });

    it("tells a server that cannot be reached by status 0", async () => {
        globalThis.fetch = jest.fn().mockRejectedValue(new TypeError("Network request failed"));

        expect((await failure(request("GET", "/api/me"))).status).toBe(0);
    });
});
