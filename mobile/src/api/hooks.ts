import { useFocusEffect } from "expo-router";
import { useCallback, useEffect, useRef, useState } from "react";

import { useSession } from "../auth/session";
import { failureText, problemText } from "../texts";
import { ApiError } from "./client";

/**
 * Reads one thing from the server when the screen opens. Gives undefined until it arrives;
 * reload() reads it again, such as after a save that changed it. A null path reads nothing,
 * such as the data of a student not yet added.
 */
export function useLoad<T>(path: string | null, options: LoadOptions = {}) {
    const loaded = useLoader<T>(path, options);
    const { reload } = loaded;
    useEffect(() => {
        void reload();
    }, [reload]);
    return loaded;
}

/**
 * The same, read again each time the screen comes back into view: a list that another screen
 * may have changed, such as the students after one was corrected.
 */
export function useLoadOnFocus<T>(path: string | null, options: LoadOptions = {}) {
    const loaded = useLoader<T>(path, options);
    const { reload } = loaded;
    useFocusEffect(useCallback(() => {
        void reload();
    }, [reload]));
    return loaded;
}

/** How to read: absentIfNotFound takes a 404 for "there is none", such as no timetable yet. */
export interface LoadOptions {
    absentIfNotFound?: boolean;
}

function useLoader<T>(path: string | null, { absentIfNotFound = false }: LoadOptions) {
    const { call } = useSession();
    const [data, setData] = useState<T>();
    const [error, setError] = useState<string>();
    // True once the server said there is none (404), with absentIfNotFound.
    const [absent, setAbsent] = useState(false);
    // Only the latest read counts: a slow answer to an older one is dropped.
    const round = useRef(0);

    /** True once it was read (or found absent); false if it failed or a newer read began. */
    const reload = useCallback(async (): Promise<boolean> => {
        round.current += 1;
        const asked = round.current;
        if (path === null) {
            return true;
        }
        setError(undefined);
        try {
            const read = await call<T>("GET", path);
            if (asked !== round.current) {
                return false;
            }
            setData(read);
            setAbsent(false);
            return true;
        } catch (failure) {
            if (asked !== round.current) {
                return false;
            }
            if (absentIfNotFound && failure instanceof ApiError && failure.status === 404) {
                setData(undefined);
                setAbsent(true);
                return true;
            }
            setAbsent(false);
            setError(failureText(failure));
            return false;
        }
    }, [call, path, absentIfNotFound]);

    return { data, error, absent, reload };
}

/** The server's problems with the data, as text by field, such as "work[2].end". */
export type Problems = Record<string, string>;

const NO_TEXTS: Record<string, string> = {};

/**
 * Sends a change and keeps what went wrong: problems by field when the server checked the
 * data (400 with problems), otherwise one message for the whole screen.
 *
 * @param texts the screen's own words for some problems, by field and code, such as
 *              "name DUPLICATE"; a constant, not made anew at each drawing
 */
export function useSave(texts: Record<string, string> = NO_TEXTS) {
    const [saving, setSaving] = useState(false);
    const [problems, setProblems] = useState<Problems>({});
    const [error, setError] = useState<string>();

    /** Runs the change; true if it went through. */
    const save = useCallback(async (change: () => Promise<unknown>) => {
        setSaving(true);
        setProblems({});
        setError(undefined);
        try {
            await change();
            return true;
        } catch (failure) {
            const found = failure instanceof ApiError ? failure.body.problems ?? [] : [];
            if (found.length > 0) {
                setProblems(Object.fromEntries(
                    found.map(({ field, code }) => [field,
                        texts[`${field} ${code}`] ?? problemText(field, code)])));
                setError("Κάτι δεν πάει καλά. Δες τα μηνύματα πιο πάνω, στα πεδία.");
            } else {
                setError(failureText(failure));
            }
            return false;
        } finally {
            setSaving(false);
        }
    }, [texts]);

    /**
     * Forgets what the server said: after any edit, a problem of "preferences[1]" may now be
     * about another row.
     */
    const forget = useCallback(() => {
        setProblems({});
        setError(undefined);
    }, []);

    return { saving, problems, error, save, forget };
}

/** The problems of one list, such as "work": of the list itself, and by row. */
export function problemsOfList(problems: Problems, list: string) {
    let ofList: string | undefined;
    const byRow: Record<number, string> = {};
    for (const [field, text] of Object.entries(problems)) {
        if (field === list) {
            ofList = text;
        }
        const row = new RegExp(`^${list}\\[(\\d+)\\]`).exec(field);
        if (row?.[1] !== undefined) {
            byRow[Number(row[1])] ??= text;
        }
    }
    return { ofList, byRow };
}
