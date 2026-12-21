/** An answer of the server, as much of Response as the app reads. */
export function answer(status: number, body?: unknown, headers: Record<string, string> = {}) {
    return {
        ok: status >= 200 && status < 300,
        status,
        headers: { get: (name: string) => headers[name] ?? null },
        json: async () => {
            if (body === undefined) {
                throw new SyntaxError("No body");
            }
            return body;
        },
    };
}

/** Replaces fetch with one that gives these answers in turn; returns it to read the calls. */
export function serverAnswers(...answers: ReturnType<typeof answer>[]): jest.Mock {
    const fake = jest.fn();
    answers.forEach((next) => fake.mockResolvedValueOnce(next));
    globalThis.fetch = fake as unknown as typeof fetch;
    return fake;
}

/** The JSON body that the app sent in call number {@code index}. */
export function sentBody(fake: jest.Mock, index: number): unknown {
    return JSON.parse(fake.mock.calls[index][1].body);
}

type Answer = ReturnType<typeof answer>;

/**
 * Replaces fetch with a server that answers by method and path, such as "GET /api/me", in
 * whatever order the screen asks. A list gives its answers in turn and then repeats the last.
 * An unknown route is a 404, so a forgotten route shows up as an error on the screen.
 */
export function serverRoutes(routes: Record<string, Answer | Answer[]>): jest.Mock {
    const served = new Map<string, number>();
    const fake = jest.fn(async (url: string, init: { method: string }) => {
        const route = `${init.method} ${new URL(url).pathname}`;
        const found = routes[route];
        if (found === undefined) {
            return answer(404, { code: "NOT_FOUND" });
        }
        const list = Array.isArray(found) ? found : [found];
        const index = served.get(route) ?? 0;
        served.set(route, index + 1);
        return list[Math.min(index, list.length - 1)];
    });
    globalThis.fetch = fake as unknown as typeof fetch;
    return fake;
}

/** The JSON bodies the app sent to one route, such as "PUT /api/week", in order. */
export function bodiesSentTo(fake: jest.Mock, route: string): unknown[] {
    return fake.mock.calls
        .filter(([url, init]) => `${init.method} ${new URL(url).pathname}` === route)
        .map(([, init]) => JSON.parse(init.body));
}
