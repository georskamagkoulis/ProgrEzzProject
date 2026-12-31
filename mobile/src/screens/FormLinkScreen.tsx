import { useRef, useState } from "react";
import { Alert, Share } from "react-native";

import { ApiError } from "../api/client";
import { useLoad } from "../api/hooks";
import { FormLink } from "../api/types";
import { useSession } from "../auth/session";
import { apiUrl } from "../config";
import { failureText } from "../texts";
import { Button, ErrorText, Loading, Notice, Paragraph, Screen } from "../ui/components";

/** The address students open; the secret is after the #, which browsers never send. */
export function formAddress(token: string): string {
    return `${apiUrl()}/form#${token}`;
}

/** Why the form did not change: it opens only once the teacher has a region to show in it. */
function changeFailureText(failure: unknown): string {
    if (failure instanceof ApiError
        && failure.body.problems?.some(({ field }) => field === "regions") === true) {
        return "Βάλε πρώτα τις περιοχές που κάνεις μαθήματα: από την αρχική, «Ώρες και μαθήματα», "
            + "«Οι περιοχές μου». Από αυτές διαλέγουν οι μαθητές.";
    }
    return failureText(failure);
}

/** A change of the form; isMade tells from the form as it is now whether it went through. */
interface Change {
    request: () => Promise<FormLink>;
    isMade: (now: FormLink) => boolean;
    done: string;
}

/**
 * One form per teacher: open it, send its link to students, close it, or replace it.
 *
 * A change whose answer was lost may still have been made, and the link on the screen may no
 * longer work. So after a failure the form is read again, and until that succeeds no link is
 * offered. The link is also read right before it is sent: the server may finish a change after
 * the app gave up on it, and another phone may have replaced the link.
 */
export default function FormLinkScreen() {
    const { call } = useSession();
    const loaded = useLoad<FormLink>("/api/form-link");
    const [link, setLink] = useState<FormLink>();
    const [busy, setBusy] = useState<"change" | "share">();
    // A ref, not state: a second press may come before the screen is drawn again.
    const underway = useRef(false);
    const [error, setError] = useState<string>();
    const [notice, setNotice] = useState<string>();
    // A change that failed, while the form could not be read again.
    const [unsure, setUnsure] = useState<{ change: Change; failure: unknown }>();
    const shown = link ?? loaded.data;

    async function oneAtATime(what: "change" | "share", work: () => Promise<void>) {
        if (underway.current) {
            return;
        }
        underway.current = true;
        setBusy(what);
        setError(undefined);
        setNotice(undefined);
        try {
            await work();
        } finally {
            underway.current = false;
            setBusy(undefined);
        }
    }

    const change = (wanted: Change) => oneAtATime("change", async () => {
        try {
            setLink(await wanted.request());
            setNotice(wanted.done);
        } catch (failure) {
            await readAfter(wanted, failure);
        }
    });

    /** Shows the form as it really is after a failure, and whether the change was made. */
    async function readAfter(wanted: Change, failure: unknown) {
        try {
            const now = await call<FormLink>("GET", "/api/form-link");
            setLink(now);
            setUnsure(undefined);
            if (wanted.isMade(now)) {
                setNotice(wanted.done);
            } else {
                // The server answers again, so "no connection" would no longer be true. Nor is
                // it certain that nothing changed: a slow server may still be at it.
                setError(failure instanceof ApiError && failure.status === 0
                    ? "Η αλλαγή δεν φαίνεται να έγινε. Δοκίμασε ξανά." : changeFailureText(failure));
            }
        } catch {
            setUnsure({ change: wanted, failure });
        }
    }

    const share = () => oneAtATime("share", async () => {
        try {
            const now = await call<FormLink>("GET", "/api/form-link");
            setLink(now);
            if (!now.open || now.token === null) {
                setError("Η φόρμα έκλεισε στο μεταξύ. Άνοιξέ την για να στείλεις το link.");
                return;
            }
            await Share.share({
                message: "Συμπλήρωσε τις ώρες που μπορείς για ιδιαίτερα: "
                    + formAddress(now.token),
            });
        } catch (failure) {
            setError(failure instanceof ApiError ? failureText(failure)
                : "Δεν άνοιξε η κοινοποίηση. Δοκίμασε ξανά.");
        }
    });

    function askForNewLink(oldToken: string) {
        Alert.alert("Νέο link για τη φόρμα;",
            "Το παλιό link θα σταματήσει να δουλεύει. Όσοι έχουν ήδη απαντήσει δεν χάνουν "
                + "τίποτα. Χρήσιμο αν το link έφτασε σε όσους δεν έπρεπε.",
            [
                { text: "Όχι", style: "cancel" },
                {
                    text: "Νέο link",
                    onPress: () => void change({
                        request: () => call<FormLink>("POST", "/api/form-link/renewal"),
                        isMade: (now) => now.token !== oldToken,
                        done: "Έτοιμο το νέο link. Στείλ' το ξανά στους μαθητές.",
                    }),
                },
            ]);
    }

    if (shown === undefined) {
        return <Loading error={loaded.error} onRetry={() => void loaded.reload()} />;
    }
    if (unsure !== undefined) {
        return <Loading error={busy !== undefined ? undefined
            : "Δεν ξέρω αν έγινε η αλλαγή. Μη στείλεις link πριν δεις εδώ ποιο ισχύει."}
            onRetry={() => void oneAtATime("change",
                () => readAfter(unsure.change, unsure.failure))} />;
    }
    const { token, open } = shown;
    return (
        <Screen>
            <Paragraph>
                {open
                    ? "Η φόρμα είναι ανοιχτή: οι μαθητές με το link δηλώνουν τις ώρες τους."
                    : "Η φόρμα είναι κλειστή: κανείς δεν μπορεί να τη συμπληρώσει."}
            </Paragraph>
            {notice !== undefined && <Notice>{notice}</Notice>}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            {open && token !== null && (
                <Button title="Στείλε το link στους μαθητές" busy={busy === "share"}
                    disabled={busy !== undefined} onPress={() => void share()} />
            )}
            <Button title={open ? "Κλείσε τη φόρμα" : "Άνοιξε τη φόρμα"} secondary={open}
                busy={busy === "change"} disabled={busy !== undefined}
                onPress={() => void change({
                    request: () => call<FormLink>("PUT", "/api/form-link", { open: !open }),
                    isMade: (now) => now.open !== open,
                    done: open ? "Η φόρμα έκλεισε." : "Η φόρμα άνοιξε.",
                })} />
            {token !== null && (
                <Button title="Νέο link" secondary disabled={busy !== undefined}
                    onPress={() => askForNewLink(token)} />
            )}
        </Screen>
    );
}
