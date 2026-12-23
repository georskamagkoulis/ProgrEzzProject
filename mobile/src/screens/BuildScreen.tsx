import { useCallback, useState } from "react";

import { startAnother, startBuild, startFailureText } from "../api/build";
import { useLoadOnFocus } from "../api/hooks";
import { BuildStatus, Timetable, TimetableChoices } from "../api/types";
import { isUnderway, useBuildStatus } from "../api/useBuildStatus";
import { useChoose } from "../api/useChoose";
import { useSession } from "../auth/session";
import { BUILD_FAILURES, tradeText } from "../texts";
import { ChangesNotice, hasNews } from "../ui/ChangesNotice";
import { Button, ErrorText, Loading, Notice, Paragraph, Screen } from "../ui/components";
import { Choices, Section } from "../ui/inputs";
import { TimetableView } from "../ui/TimetableView";

const DRAFTS = "/api/timetables/drafts";

/** How the build goes, in the teacher's words; nothing once it failed. */
export function progressText(status: BuildStatus): string | undefined {
    if (status.state === "QUEUED") {
        return "Περιμένει τη σειρά του. Ξεκινά σε λίγο.";
    }
    if (status.state === "DONE") {
        if (status.kind === "BUILD") {
            return "Το πρόγραμμα είναι έτοιμο.";
        }
        return status.noMoreAlternatives
            ? "Δεν βρέθηκε άλλη εναλλακτική."
            : "Βρέθηκε μία ακόμα εναλλακτική.";
    }
    if (status.state !== "RUNNING") {
        return undefined;
    }
    if (status.kind === "ANOTHER") {
        return "Ψάχνεται μία ακόμα εναλλακτική.";
    }
    return status.choices === null
        ? "Φτιάχνεται το πρόγραμμα. Θέλει περίπου ένα λεπτό. Μπορείς να φύγεις από την οθόνη "
            + "και να γυρίσεις."
        : "Αυτό είναι το καλύτερο πρόγραμμα. Ψάχνονται ακόμα εναλλακτικές.";
}

/**
 * The alternative that "one more" just found; undefined if the last work was anything else.
 * The server numbers timetables as it saves them, so the newest has the largest id.
 */
export function newestId(status: BuildStatus | undefined): number | undefined {
    const found = status?.kind === "ANOTHER" && status.state === "DONE"
        && !status.noMoreAlternatives;
    const ids = found
        ? status.choices?.alternatives.map(({ timetable }) => timetable.id) ?? [] : [];
    return ids.length === 0 ? undefined : Math.max(...ids);
}

/**
 * The best first, then each alternative, cheapest first, by the timetable's id: a new
 * alternative may come before the one the teacher is looking at, so it is marked.
 */
function options(choices: TimetableChoices, newest: number | undefined) {
    return [
        { value: choices.best.id, text: "Το καλύτερο" },
        ...choices.alternatives.map((alternative, index) => ({
            value: alternative.timetable.id,
            text: `Εναλλακτική ${index + 1}`
                + (alternative.timetable.id === newest ? " (νέα)" : ""),
        })),
    ];
}

/** One of the choices in full: what it costs, what changed, and the button to use it. */
function Choice({ choices, shownId, activeId, choosing }: {
    choices: TimetableChoices;
    shownId: number;
    activeId: number | undefined;
    choosing: ReturnType<typeof useChoose>;
}) {
    const { choose, choosingId, error } = choosing;
    const alternative = choices.alternatives
        .find((candidate) => candidate.timetable.id === shownId);
    const timetable: Timetable = alternative?.timetable ?? choices.best;
    return (
        <>
            {alternative !== undefined && (
                <Paragraph>{`Σε σχέση με το καλύτερο: ${tradeText(alternative.pays)}`}</Paragraph>
            )}
            <ChangesNotice timetable={timetable} />
            {timetable.id === activeId
                ? <Paragraph>Αυτό είναι το πρόγραμμα που χρησιμοποιείς τώρα.</Paragraph>
                : <Button title="Αυτό θέλω" busy={choosingId === timetable.id}
                    disabled={choosingId !== undefined}
                    onPress={() => void choose(timetable)} />}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            <TimetableView timetable={timetable} />
        </>
    );
}

/**
 * The timetable being made, and then the choices of the latest build: how the build goes,
 * every few seconds; the best as soon as it is saved, then the alternatives, each with what
 * it costs; "one more"; and the button that makes one the timetable in use. When the server
 * knows of no build since it started, or the build ended before it saved anything, the
 * choices are those of the last build in the database.
 */
export default function BuildScreen() {
    const { call } = useSession();
    const { status, error, none, askAgain } = useBuildStatus();
    const underway = status !== undefined && isUnderway(status);
    const fromDrafts = none || (status !== undefined && !underway && status.choices === null);
    const drafts = useLoadOnFocus<TimetableChoices>(fromDrafts ? DRAFTS : null, {
        absentIfNotFound: true,
    });
    const active = useLoadOnFocus<Timetable>("/api/timetables/active", {
        absentIfNotFound: true,
    });
    // What was shown when the teacher pressed a button: it stays busy until the server tells
    // something newer, so the old failure does not show again in between.
    const [pressedOn, setPressedOn] = useState<{
        button: string;
        status?: BuildStatus;
        none: boolean;
    }>();
    const [startError, setStartError] = useState<string>();
    const [pickedId, setPickedId] = useState<number>();
    const busy = (button: string) => pressedOn?.button === button
        && pressedOn.status === status && pressedOn.none === none;
    const { reload: reloadDrafts } = drafts;
    const readAgain = useCallback(() => {
        askAgain();
        void reloadDrafts();
    }, [askAgain, reloadDrafts]);
    // Here, not in Choice: what it says must outlive the choices it was about.
    const choosing = useChoose(readAgain);

    function pick(id: number) {
        setPickedId(id);
        choosing.forget();
    }

    async function start(button: string, what: typeof startBuild) {
        setPressedOn({ button, status, none });
        setStartError(undefined);
        choosing.forget();
        try {
            await what(call);
            askAgain();
        } catch (failure) {
            setStartError(startFailureText(failure));
            setPressedOn(undefined);
        }
    }

    if (status === undefined && !none) {
        return <Loading error={error} onRetry={askAgain} />;
    }
    if (none && drafts.data === undefined && !drafts.absent) {
        return <Loading error={drafts.error} onRetry={() => void drafts.reload()} />;
    }
    const progress = status === undefined ? undefined : progressText(status);
    const failed = status?.state === "FAILED" ? status.failure ?? "SERVER_ERROR" : undefined;
    const choices = (fromDrafts ? drafts.data : status?.choices) ?? null;
    const neverBuilt = none && drafts.absent;
    // What the teacher picked, while it exists: a new build replaces them all.
    const picked = choices?.alternatives.find(({ timetable }) => timetable.id === pickedId);
    const shown = picked?.timetable ?? choices?.best;
    const shownId = shown?.id;
    // About the one shown, as its notice is: it may say to make a new timetable.
    const outOfDate = shown !== undefined && !underway && hasNews(shown);
    // The server refuses one more next to a best that lost lessons.
    const canAskAnother = !underway && !(status?.noMoreAlternatives ?? false)
        && !(choices?.best.needsRebuild ?? false);

    return (
        <Screen>
            {neverBuilt && <Paragraph>Δεν έχεις φτιάξει πρόγραμμα ακόμα.</Paragraph>}
            {fromDrafts && choices !== null && (
                <Paragraph>Οι επιλογές του τελευταίου προγράμματος που έφτιαξες.</Paragraph>
            )}
            {progress !== undefined && <Notice>{progress}</Notice>}
            {failed !== undefined && startError === undefined && (
                <ErrorText>{BUILD_FAILURES[failed]}</ErrorText>
            )}
            {(none || failed !== undefined || outOfDate) && (
                <Button title={neverBuilt ? "Φτιάξε πρόγραμμα" : "Φτιάξε νέο πρόγραμμα"}
                    busy={busy("build")} onPress={() => void start("build", startBuild)} />
            )}
            {startError !== undefined && <ErrorText>{startError}</ErrorText>}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            {fromDrafts && drafts.error !== undefined && <ErrorText>{drafts.error}</ErrorText>}
            {choices !== null && shownId !== undefined && (
                <Section title="Ποιο θέλεις;">
                    <Choices label="Δες" options={options(choices, newestId(status))}
                        value={shownId} onChange={pick} />
                    {canAskAnother && (
                        <Button title="Κι άλλη εναλλακτική" secondary busy={busy("another")}
                            onPress={() => void start("another", startAnother)} />
                    )}
                    <Choice choices={choices} shownId={shownId} activeId={active.data?.id}
                        choosing={choosing} />
                </Section>
            )}
        </Screen>
    );
}
