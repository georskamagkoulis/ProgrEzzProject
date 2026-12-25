import { useFocusEffect } from "expo-router";
import { useCallback, useRef, useState } from "react";

import { useSession } from "../auth/session";
import { failureText } from "../texts";
import { ApiError } from "./client";
import { BuildStatus } from "./types";

/** How often the app asks how the build is going: a build takes about a minute. */
export const POLL_MS = 3000;

/** Shorter than for other requests: it only reads, and the app asks again by itself. */
export const ASK_TIMEOUT_MS = 10_000;

/** Whether the server is still working on it, so the app should ask again. */
export function isUnderway(status: BuildStatus): boolean {
    return status.state === "QUEUED" || status.state === "RUNNING";
}

/**
 * Asks the server how the latest build is going, every few seconds while the screen is in
 * view and the build is under way. Asking stops when the screen goes out of view, and starts
 * again when it comes back. A network failure is shown, and the app keeps asking.
 *
 * none is true when the server knows of no build since it started (404).
 */
export function useBuildStatus() {
    const { call } = useSession();
    const [status, setStatus] = useState<BuildStatus>();
    const [error, setError] = useState<string>();
    const [none, setNone] = useState(false);
    // Asks now, while the screen is in view, such as after the teacher starts the build again.
    const askNow = useRef<() => void>(undefined);

    useFocusEffect(useCallback(() => {
        let stopped = false;
        let timer: ReturnType<typeof setTimeout> | undefined;
        // Only the latest round counts: an answer to an older question is dropped.
        let round = 0;
        const askLater = (afterMs = POLL_MS) => {
            timer = setTimeout(() => void ask(round), afterMs);
        };
        const isOld = (asked: number) => stopped || asked !== round;
        async function ask(asked: number) {
            try {
                const now = await call<BuildStatus>("GET", "/api/timetables/build",
                    undefined, ASK_TIMEOUT_MS);
                if (isOld(asked)) {
                    return;
                }
                setStatus(now);
                setNone(false);
                setError(undefined);
                if (isUnderway(now)) {
                    askLater();
                }
            } catch (failure) {
                if (isOld(asked)) {
                    return;
                }
                if (failure instanceof ApiError && failure.status === 404) {
                    // Such as after a restart of the server: what was shown no longer holds.
                    setStatus(undefined);
                    setError(undefined);
                    setNone(true);
                } else if (!(failure instanceof ApiError && failure.signedOut)) {
                    setError(failureText(failure));
                    // Too many requests: wait as long as the server asks.
                    const waitMs = failure instanceof ApiError ? failure.retryAfter * 1000 : 0;
                    askLater(Math.max(POLL_MS, waitMs));
                }
            }
        }
        askNow.current = () => {
            clearTimeout(timer);
            round += 1;
            void ask(round);
        };
        void ask(round);
        return () => {
            stopped = true;
            clearTimeout(timer);
            askNow.current = undefined;
        };
    }, [call]));

    const askAgain = useCallback(() => askNow.current?.(), []);
    return { status, error, none, askAgain };
}
