import { useRef, useState } from "react";

import { useSession } from "../auth/session";
import { failureText } from "../texts";
import { ApiError } from "./client";

/** What became of the last press; read before the lists, which show who is still untold. */
export interface Outcome {
    text: string;
    failed: boolean;
}

function outcomeOf(failure: unknown): Outcome {
    if (failure instanceof ApiError
        && (failure.status === 404 || failure.body.code === "CHANGED_MEANWHILE")) {
        return {
            text: "Κάτι άλλαξε στο μεταξύ, και δεν στάλθηκε τίποτα τώρα. Δες ποιοι μένουν και "
                + "δοκίμασε ξανά.",
            failed: true,
        };
    }
    if (!(failure instanceof ApiError) || failure.status === 0 || failure.status >= 500) {
        // A lost answer may hide emails that will leave: never say that none was sent.
        return {
            text: "Δεν ήρθε απάντηση από τον server. Όσοι φαίνονται ακόμα εδώ δεν "
                + "πήραν email.",
            failed: true,
        };
    }
    return { text: failureText(failure), failed: true };
}

/**
 * Asks the server to email the students of a list, and reads the list again afterwards. The
 * path is where the list is read from and sent to.
 */
export function useSendNews<T>(path: string,
    news: { data: T | undefined; reload: () => Promise<boolean> }) {
    const { call } = useSession();
    const [sending, setSending] = useState(false);
    const [outcome, setOutcome] = useState<Outcome>();
    // The list as it was at the last press: old until any later read replaces it.
    const [pressed, setPressed] = useState<T>();
    // A ref, not state: a second press may come before the screen is drawn again.
    const underway = useRef(false);

    /** Sends what the teacher saw; body is the part of it that the server compares. */
    async function send(body: unknown) {
        if (underway.current) {
            return;
        }
        underway.current = true;
        setSending(true);
        setOutcome(undefined);
        setPressed(news.data);
        try {
            await call("POST", path, body);
            setOutcome({ text: "Έγινε. Τα emails φεύγουν σε λίγο.", failed: false });
        } catch (failure) {
            setOutcome(outcomeOf(failure));
        }
        await news.reload();
        underway.current = false;
        setSending(false);
    }

    /** True if the list on the screen is from before the press, and must not be shown. */
    const unread = !sending && pressed !== undefined && news.data === pressed;
    return { send, sending, outcome, unread };
}
