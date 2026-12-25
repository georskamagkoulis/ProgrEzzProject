import { useCallback, useRef, useState } from "react";
import { AccessibilityInfo } from "react-native";

import { useSession } from "../auth/session";
import { failureText } from "../texts";
import { ApiError } from "./client";
import { LessonTime, Readiness, RearrangedWeek, TimetableLesson } from "./types";

/** A cancellation, and the week the server proposes for it; nothing is saved yet. */
export interface Proposal {
    cancelled: TimetableLesson;
    makeUp: boolean;
    week: RearrangedWeek;
}

/** What went wrong; with missing, what the teacher should fill in first. */
export interface CancelFailure {
    text: string;
    missing?: Readiness;
    /** The lesson it is about, to say it beside its button. */
    lessonId?: number;
}

const CHANGED = "Κάτι άλλαξε στο μεταξύ. Δες την εβδομάδα όπως είναι τώρα.";

function cancelFailureText(failure: unknown): string {
    if (!(failure instanceof ApiError)) {
        return failureText(failure);
    }
    const code = failure.body.code;
    if (failure.status === 404 || code === "CHANGED_MEANWHILE") {
        return CHANGED;
    }
    if (code === "NOT_READY") {
        return "Για την ακύρωση λείπουν στοιχεία.";
    }
    if (code === "NO_WEEK_FOUND") {
        return "Μάλλον το πρόγραμμά σου δεν ταιριάζει πια με τα στοιχεία σου, όπως τις ώρες του "
            + "φροντιστηρίου ή τους χρόνους μετακίνησης. Φτιάξε νέο πρόγραμμα.";
    }
    if (failure.status === 429) {
        return "Ο server είναι απασχολημένος. Δοκίμασε ξανά σε λίγα δευτερόλεπτα.";
    }
    const problems = failure.body.problems?.map((problem) => problem.code) ?? [];
    if (problems.includes("ALREADY_BEGUN")) {
        return "Ήρθε ήδη η ώρα του μαθήματος, άρα δεν αλλάζει πια.";
    }
    if (problems.includes("ALREADY_CANCELLED") || problems.includes("TOO_LONG")) {
        return CHANGED;
    }
    return failureText(failure);
}

/** Whether what the screen shows may be out of date, so it should be read again. */
function isStale(failure: unknown): boolean {
    return failure instanceof ApiError
        && (failure.status === 400 || failure.status === 404
            || failure.body.code === "CHANGED_MEANWHILE");
}

/** Whether the server may have saved a change all the same: its answer was lost, or broken. */
function mayBeSaved(failure: unknown): boolean {
    return !(failure instanceof ApiError) || failure.status === 0 || failure.status >= 500;
}

/**
 * What to tell after a save that failed. Neither text says that nothing changed: a lost answer
 * may hide a saved change, and a busy server may still be saving an earlier try.
 */
function saveFailureText(failure: unknown): string | undefined {
    if (mayBeSaved(failure)) {
        return "Δεν ήρθε απάντηση από τον server. Δες εδώ αν έγινε η αλλαγή, "
            + "πριν τη ζητήσεις ξανά.";
    }
    if (failure instanceof ApiError && failure.status === 429) {
        return "Ο server ήταν απασχολημένος. Σε λίγα δευτερόλεπτα άνοιξε ξανά αυτή την οθόνη, "
            + "και αν δεν έχει γίνει η αλλαγή, ζήτησέ την πάλι.";
    }
    return undefined;
}

/** The times of a proposal, as the server compares them with those of today's data. */
function timesOf(lessons: TimetableLesson[]): LessonTime[] {
    return lessons.map(({ id, day, start, end }) => ({ lessonId: id, day, start, end }));
}

/** The server works the week out while the app waits, and may first wait for its turn. */
const WORK_OUT_TIMEOUT_MS = 60_000;

/**
 * Cancels lessons of one week in two steps, as the server does: propose() shows what would
 * change, and confirm() saves exactly that. undo() takes back all the changes of a week.
 *
 * One request at a time. After every save, whatever its answer, read() must read the weeks
 * again before the screen shows one: until it could, unread says why. Otherwise a lost answer
 * would look like a change that was not made, and nobody would tell the students.
 */
export function useCancel(read: () => Promise<boolean>) {
    const { call } = useSession();
    const [proposal, setProposal] = useState<Proposal>();
    const [failure, setFailure] = useState<CancelFailure>();
    const [unread, setUnread] = useState<string>();
    const [busy, setBusy] = useState(false);
    const [proposingId, setProposingId] = useState<number>();
    // A ref, not state: a second press may come before the screen is drawn again.
    const underway = useRef(false);

    const oneAtATime = useCallback(async (work: () => Promise<void>) => {
        if (underway.current) {
            return;
        }
        underway.current = true;
        setBusy(true);
        setFailure(undefined);
        try {
            await work();
        } finally {
            underway.current = false;
            setBusy(false);
        }
    }, []);

    /** Reads the weeks again after a save; why is what to tell if that fails. */
    const readOrTell = useCallback(async (why: string) => {
        setUnread(await read() ? undefined : why);
    }, [read]);

    /** The failure in words, and with NOT_READY also what is missing. */
    const describe = useCallback(async (refusal: unknown): Promise<CancelFailure> => {
        const notReady = refusal instanceof ApiError && refusal.body.code === "NOT_READY";
        // Without the report the sentence still stands, only without where to fix it.
        const missing = notReady
            ? await call<Readiness>("GET", "/api/weeks/readiness").catch(() => undefined)
            : undefined;
        return { text: cancelFailureText(refusal), missing };
    }, [call]);

    const propose = useCallback((weekStart: string, lesson: TimetableLesson,
        makeUp: boolean) => oneAtATime(async () => {
        setProposingId(lesson.id);
        try {
            const week = await call<RearrangedWeek>("POST", "/api/weeks/proposals",
                { weekStart, cancellations: [{ lessonId: lesson.id, makeUp }] },
                WORK_OUT_TIMEOUT_MS);
            // Its time as the server knows it: the screen may be older than the proposal.
            const { day, start, end } = week.before.find((time) => time.lessonId === lesson.id)
                ?? lesson;
            setProposal({ cancelled: { ...lesson, day, start, end }, makeUp, week });
            AccessibilityInfo.announceForAccessibility("Δες τι θα αλλάξει και επιβεβαίωσε.");
        } catch (refusal) {
            setFailure({ ...await describe(refusal), lessonId: lesson.id });
            if (isStale(refusal)) {
                await read();
            }
        } finally {
            setProposingId(undefined);
        }
    }), [call, oneAtATime, describe, read]);

    /** Sends a change that the server saves, and then shows the week as it really is. */
    const save = useCallback((request: () => Promise<unknown>, done: string) =>
        oneAtATime(async () => {
            let outcome = `${done} Δεν μπόρεσα όμως να ξαναδιαβάσω την εβδομάδα.`;
            try {
                await request();
                AccessibilityInfo.announceForAccessibility(done);
            } catch (refusal) {
                const unsure = mayBeSaved(refusal);
                outcome = unsure
                    ? "Δεν ήρθε απάντηση, και δεν ξέρω αν αποθηκεύτηκε η αλλαγή."
                    : cancelFailureText(refusal);
                const text = saveFailureText(refusal);
                setFailure(text === undefined ? await describe(refusal) : { text });
            }
            await readOrTell(outcome);
            setProposal(undefined);
        }), [oneAtATime, describe, readOrTell]);

    const confirm = useCallback(({ cancelled, makeUp, week }: Proposal) =>
        save(() => call("POST", "/api/weeks/changes", {
            weekStart: week.weekStart,
            cancellations: [{ lessonId: cancelled.id, makeUp }],
            seen: { before: week.before, after: timesOf(week.lessons) },
        }, WORK_OUT_TIMEOUT_MS), "Η αλλαγή αποθηκεύτηκε."), [call, save]);

    const undo = useCallback((weekStart: string) =>
        save(() => call("DELETE", `/api/weeks/${weekStart}/changes`),
            "Η εβδομάδα είναι πάλι όπως πριν."), [call, save]);

    /** Leaves the proposal: nothing of it was sent. */
    const drop = useCallback(() => setProposal(undefined), []);

    /** Forgets the last failure, such as when the teacher looks at another week. */
    const forget = useCallback(() => setFailure(undefined), []);

    /** Tries again to read the week after a save. */
    const readAgain = useCallback(() => readOrTell(unread ?? ""), [readOrTell, unread]);

    return { proposal, failure, unread, busy, proposingId, propose, confirm, undo, drop, forget,
        readAgain };
}
