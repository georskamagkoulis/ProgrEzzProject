import { BUILD_FAILURES, failureText } from "../texts";
import { ApiError } from "./client";
type Call = <T>(method: "POST", path: string) => Promise<T>;

/**
 * Starts "make timetable". The server answers 202 at once; the build runs on its own, and a
 * second press while it runs finds the same build. The client reads no body of a 202: how the
 * build goes comes from GET /api/timetables/build.
 */
export async function startBuild(call: Call): Promise<void> {
    await call<void>("POST", "/api/timetables/build");
}

/** Why the build did not start: data is missing (409 NOT_READY), or any other failure. */
export function startFailureText(failure: unknown): string {
    return failure instanceof ApiError && failure.body.code === "NOT_READY"
        ? BUILD_FAILURES.NOT_READY
        : failureText(failure);
}

/** Starts "one more alternative" of the latest build; how it goes comes the same way. */
export async function startAnother(call: Call): Promise<void> {
    await call<void>("POST", "/api/timetables/another");
}
