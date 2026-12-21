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
