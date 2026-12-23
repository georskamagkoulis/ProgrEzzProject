import { router, useFocusEffect } from "expo-router";
import { useCallback, useRef, useState } from "react";
import { Alert } from "react-native";

import { useSession } from "../auth/session";
import { failureText } from "../texts";
import { ApiError } from "./client";
import { Timetable } from "./types";

/** Asks the teacher whether to use a timetable that needs rebuilding; false if they leave. */
function askToAccept(): Promise<boolean> {
    return new Promise((resolve) => {
        Alert.alert(
            "Να το κρατήσεις έτσι;",
            "Σβήστηκαν μαθητές ή μαθήματα μετά από αυτό το πρόγραμμα, άρα λείπουν μαθήματα. "
                + "Μπορείς να φτιάξεις νέο πρόγραμμα, ή να κρατήσεις αυτό όπως είναι.",
            [
                { text: "Όχι", style: "cancel", onPress: () => resolve(false) },
                { text: "Ναι, αυτό θέλω", onPress: () => resolve(true) },
            ],
            { cancelable: true, onDismiss: () => resolve(false) },
        );
    });
}

/** Whether the choices shown are out of date: a new build replaced them, or one changed. */
function isStale(failure: unknown): boolean {
    return failure instanceof ApiError
        && (failure.status === 404 || failure.body.code === "CHANGED_MEANWHILE");
}

/**
 * Makes a timetable the one in use, then shows it. A timetable that needs rebuilding is used
 * only once the teacher says so: the app asks first when it knows, and again if the server
 * found out meanwhile (409 NEEDS_REBUILD). onStale is called when the choices shown are out
 * of date, to read them again.
 *
 * One choice at a time for the whole screen, from the press until the answer: choosingId is
 * the timetable being chosen. Once the teacher leaves the screen, nothing more opens.
 */
export function useChoose(onStale: () => void) {
    const { call } = useSession();
    const [choosingId, setChoosingId] = useState<number>();
    const [error, setError] = useState<string>();
    // Refs, not state: a second press may come before the screen is drawn again.
    const underway = useRef(false);
    const inView = useRef(false);

    useFocusEffect(useCallback(() => {
        inView.current = true;
        return () => {
            inView.current = false;
        };
    }, []));

    const send = useCallback((timetableId: number, rebuildAccepted: boolean) =>
        call("PUT", "/api/timetables/active", { timetableId, rebuildAccepted }), [call]);

    /** Sends the choice; true once it is made, false if the teacher said no when asked. */
    const sendOrAsk = useCallback(async (timetableId: number, accepted: boolean) => {
        try {
            await send(timetableId, accepted);
            return true;
        } catch (failure) {
            const notAsked = !accepted && failure instanceof ApiError
                && failure.body.code === "NEEDS_REBUILD";
            if (!notAsked) {
                throw failure;
            }
            if (!inView.current) {
                return false;
            }
            if (!await askToAccept()) {
                // What is shown does not say yet that it needs rebuilding.
                onStale();
                return false;
            }
            await send(timetableId, true);
            return true;
        }
    }, [send, onStale]);

    const choose = useCallback(async (timetable: Timetable) => {
        if (underway.current) {
            return;
        }
        underway.current = true;
        setChoosingId(timetable.id);
        setError(undefined);
        try {
            const accepted = timetable.needsRebuild && await askToAccept();
            if (timetable.needsRebuild && !accepted) {
                return;
            }
            if (await sendOrAsk(timetable.id, accepted) && inView.current) {
                router.push("/timetable");
            }
        } catch (failure) {
            if (isStale(failure)) {
                setError("Οι επιλογές άλλαξαν στο μεταξύ. Δες τις όπως είναι τώρα και διάλεξε "
                    + "ξανά.");
                onStale();
            } else {
                setError(failureText(failure));
            }
        } finally {
            underway.current = false;
            setChoosingId(undefined);
        }
    }, [sendOrAsk, onStale]);

    /** Forgets the last error, such as when the teacher looks at another choice. */
    const forget = useCallback(() => setError(undefined), []);

    return { choose, choosingId, error, forget };
}
