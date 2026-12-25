import { apiUrl } from "../config";
import { ErrorBody } from "./types";

/**
 * A request that did not succeed. Status 0 means that no answer came, such as without
 * internet or too late: the server may still have done what was asked. retryAfter is in
 * seconds, 0 if the server did not say.
 */
export class ApiError extends Error {
    constructor(
        readonly status: number,
        readonly body: ErrorBody = {},
        readonly retryAfter = 0,
    ) {
        super(`Request failed with status ${status}`);
        this.name = "ApiError";
    }

    /** The teacher's token is unknown or expired: they must sign in again. */
    get signedOut(): boolean {
        return this.status === 401;
    }
}

/**
 * How long a request may take. A server that is off often gives no answer at all, not even a
 * refusal, such as behind the firewall of Windows: without a limit the app would seem to work
 * on forever.
 */
export const TIMEOUT_MS = 20_000;

type Method = "GET" | "POST" | "PUT" | "DELETE";

/**
 * Sends one request to the server and returns its JSON answer, or undefined when it has none
 * (202, 204). The token, when given, goes in the Authorization header only: never in the
 * address, which servers and proxies write to their logs.
 *
 * @throws ApiError for every answer that is not a success, and with status 0 when the server is
 * not reached or its whole answer does not come within timeoutMs; a change may have been saved
 */
export async function request<T>(
    method: Method,
    path: string,
    options: { body?: unknown; token?: string; timeoutMs?: number } = {},
): Promise<T> {
    const headers: Record<string, string> = { Accept: "application/json" };
    if (options.body !== undefined) {
        headers["Content-Type"] = "application/json";
    }
    if (options.token !== undefined) {
        headers.Authorization = `Bearer ${options.token}`;
    }
    // Outside the try: a wrong server address is a fault of the build, not of the network.
    const url = apiUrl() + path;
    const body = options.body === undefined ? undefined : JSON.stringify(options.body);
    const abort = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    const tooLate = new Promise<never>((_, reject) => {
        timer = setTimeout(() => {
            reject(new ApiError(0));
            abort.abort();
        }, options.timeoutMs ?? TIMEOUT_MS);
    });
    try {
        return await Promise.race([
            exchange<T>(url, { method, headers, body, signal: abort.signal }), tooLate,
        ]);
    } finally {
        clearTimeout(timer);
    }
}

/** Sends the request and reads its whole answer. */
async function exchange<T>(url: string, init: RequestInit): Promise<T> {
    let response: Response;
    try {
        response = await fetch(url, init);
    } catch {
        throw new ApiError(0);
    }
    if (!response.ok) {
        throw new ApiError(response.status, await bodyOf(response),
            Number(response.headers.get("Retry-After")) || 0);
    }
    if (response.status === 202 || response.status === 204) {
        return undefined as T;
    }
    try {
        return (await response.json()) as T;
    } catch {
        // The connection broke inside the answer.
        throw new ApiError(0);
    }
}

/** 401 and 403 have no body, and a proxy may answer with HTML. */
async function bodyOf(response: Response): Promise<ErrorBody> {
    try {
        return (await response.json()) as ErrorBody;
    } catch {
        return {};
    }
}
