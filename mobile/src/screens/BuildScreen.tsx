import { router } from "expo-router";
import { useCallback, useState } from "react";

import { ApiError } from "../api/client";
import { startAnother, startBuild, startFailureText } from "../api/build";
import { useLoadOnFocus } from "../api/hooks";
import { AdjustmentList, BuildStatus, Day, Timetable, TimetableChoices } from "../api/types";
import { useAdjust } from "../api/useAdjust";
import { isUnderway, useBuildStatus } from "../api/useBuildStatus";
import { useChoose } from "../api/useChoose";
import { useSession } from "../auth/session";
import { today } from "../clock";
import { BUILD_FAILURES, tradeText } from "../texts";
import { ChangesNotice, hasNews } from "../ui/ChangesNotice";
import { Button, ErrorText, Loading, Notice, Paragraph, Screen } from "../ui/components";
import { Choices, Section } from "../ui/inputs";
import { firstDay, ShownDay } from "../ui/DayPicker";
import { LessonActions } from "../ui/LessonActions";
import { SetAsideNotice } from "../ui/SetAsideNotice";
import { TimetableView } from "../ui/TimetableView";
import { WishesNotice } from "../ui/WishesNotice";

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

/** What the lessons of a choice need for their buttons. */
interface Adjusting {
    adjusting: ReturnType<typeof useAdjust>;
    adjustments: AdjustmentList | undefined;
    disabled: boolean;
}

/**
 * One of the choices in full: what it costs, what changed, the button to use it, and what to
 * ask about each lesson, unless adjust is undefined: while a build runs, a change would stop it.
 */
function Choice({ choices, shownId, day, activeId, choosing, adjust }: {
    choices: TimetableChoices;
    shownId: number;
    day: ShownDay;
    activeId: number | undefined;
    choosing: ReturnType<typeof useChoose>;
    adjust: Adjusting | undefined;
}) {
    const { choose, choosingId, error } = choosing;
    const alternative = choices.alternatives
        .find((candidate) => candidate.timetable.id === shownId);
    const timetable: Timetable = alternative?.timetable ?? choices.best;
    // Beside its lesson, unless a new build took the lesson away meanwhile.
    const lost = adjust?.adjusting.failure;
    const lostText = timetable.lessons
        .some((lesson) => lesson.id === lost?.lessonId && lesson.day === day.day)
        ? undefined : lost?.text;
    return (
        <>
            {alternative !== undefined && (
                <Paragraph>{`Σε σχέση με το καλύτερο: ${tradeText(alternative.pays)}`}</Paragraph>
            )}
            <ChangesNotice timetable={timetable} />
            <WishesNotice timetable={timetable} />
            {timetable.id === activeId
                ? <Paragraph>Αυτό είναι το πρόγραμμα που χρησιμοποιείς τώρα.</Paragraph>
                : <Button title="Αυτό θέλω" busy={choosingId === timetable.id}
                    disabled={choosingId !== undefined}
                    onPress={() => void choose(timetable)} />}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            {lostText !== undefined && <ErrorText>{lostText}</ErrorText>}
            <TimetableView timetable={timetable} shown={day}
                actions={adjust === undefined ? undefined
                    : (lesson) => <LessonActions lesson={lesson} {...adjust} />} />
        </>
    );
}

/**
 * The timetable being made, and then the choices of the latest build: how the build goes,
 * every few seconds; the best as soon as it is saved, then the alternatives, each with what
 * it costs; "one more"; the button that makes one the timetable in use; and, on each lesson,
 * what to keep or avoid from the next build on, which the teacher starts. When the server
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
    const choices = (fromDrafts ? drafts.data : status?.choices) ?? null;
    const adjustments = useLoadOnFocus<AdjustmentList>(
        choices === null ? null : "/api/adjustments");
    // What was shown when the teacher pressed a button: it stays busy until the server tells
    // something newer, so the old failure does not show again in between.
    const [pressedOn, setPressedOn] = useState<{
        button: string;
        status?: BuildStatus;
        none: boolean;
    }>();
    const [startError, setStartError] = useState<string>();
    const [pickedId, setPickedId] = useState<number>();
    const [pickedDay, setPickedDay] = useState<Day>();
    const busy = (button: string) => pressedOn?.button === button
        && pressedOn.status === status && pressedOn.none === none;
    const { reload: reloadDrafts } = drafts;
    const readAgain = useCallback(() => {
        askAgain();
        void reloadDrafts();
    }, [askAgain, reloadDrafts]);
    // Here, not in Choice: what it says must outlive the choices it was about.
    const choosing = useChoose(readAgain);
    const { reload: reloadAdjustments } = adjustments;
    // The choices shown when a change was made: they do not say so until they are read again.
    const [adjustedOn, setAdjustedOn] = useState<TimetableChoices | null>(null);
    const adjusting = useAdjust(useCallback(async (made: boolean) => {
        if (made) {
            setAdjustedOn(choices);
        }
        readAgain();
        await reloadAdjustments();
    }, [choices, readAgain, reloadAdjustments]));

    function pick(id: number) {
        setPickedId(id);
        // The same day of the other choice, to compare them.
        setPickedDay(day);
        choosing.forget();
        adjusting.forget();
    }

    function pickDay(picked: Day) {
        setPickedDay(picked);
        // It was beside a lesson of the other day.
        adjusting.forget();
    }

    async function start(button: string, what: typeof startBuild) {
        setPressedOn({ button, status, none });
        setStartError(undefined);
        choosing.forget();
        adjusting.forget();
        try {
            await what(call);
            askAgain();
        } catch (failure) {
            setStartError(startFailureText(failure));
            setPressedOn(undefined);
            if (failure instanceof ApiError && failure.status === 0) {
                // Only the answer may be lost: ask whether the build started.
                askAgain();
            }
        }
    }

    if (underway && startError !== undefined) {
        // It started after all.
        setStartError(undefined);
    }

    if (status === undefined && !none) {
        return <Loading error={error} onRetry={askAgain} />;
    }
    if (none && drafts.data === undefined && !drafts.absent) {
        return <Loading error={drafts.error} onRetry={() => void drafts.reload()} />;
    }
    const progress = status === undefined ? undefined : progressText(status);
    const failed = status?.state === "FAILED" ? status.failure ?? "SERVER_ERROR" : undefined;
    const neverBuilt = none && drafts.absent;
    // What the teacher picked, while it exists: a new build replaces them all.
    const picked = choices?.alternatives.find(({ timetable }) => timetable.id === pickedId);
    const shown = picked?.timetable ?? choices?.best;
    const shownId = shown?.id;
    const day = pickedDay ?? firstDay(shown?.lessons ?? [], today());
    // About the one shown, as its notice is: it may say to make a new timetable.
    const outOfDate = shown !== undefined && !underway && hasNews(shown);
    const lostLessons = choices?.best.needsRebuild ?? false;
    const adjusted = !underway && choices !== null
        && (choices.adjustmentsChanged || choices === adjustedOn);
    // The server refuses one more next to a best that lost lessons, or once the teacher asked
    // for something that this build does not know of.
    const canAskAnother = !underway && !(status?.noMoreAlternatives ?? false)
        && !lostLessons && !adjusted;
    const hasAdjustments = adjustments.data !== undefined
        && adjustments.data.locks.length + adjustments.data.forbidden.length > 0;

    return (
        <Screen>
            {neverBuilt && <Paragraph>Δεν έχεις φτιάξει πρόγραμμα ακόμα.</Paragraph>}
            {fromDrafts && choices !== null && (
                <Paragraph>Οι επιλογές του τελευταίου προγράμματος που έφτιαξες.</Paragraph>
            )}
            {/* Never both: without an answer, nobody knows that it is still being made. */}
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            {error !== undefined && underway && (
                <Paragraph>
                    Δεν ξέρω αν το πρόγραμμα φτιάχνεται ακόμα. Η εφαρμογή θα ξαναρωτήσει μόνη της
                    σε λίγο.
                </Paragraph>
            )}
            {error === undefined && progress !== undefined && <Notice>{progress}</Notice>}
            {failed !== undefined && startError === undefined && (
                <ErrorText>{BUILD_FAILURES[failed]}</ErrorText>
            )}
            {/* Also after a student with a kept lesson was erased: true in both cases. */}
            {adjusted && (
                <Paragraph>
                    Άλλαξε το τι κρατάς, τι δεν θέλεις ή τι προτιμάς. Θα μετρήσει στο επόμενο
                    πρόγραμμα.
                </Paragraph>
            )}
            {(none || failed !== undefined || outOfDate || adjusted) && (
                <Button title={neverBuilt ? "Φτιάξε πρόγραμμα" : "Φτιάξε νέο πρόγραμμα"}
                    busy={busy("build")} disabled={adjusting.sendingId !== undefined}
                    onPress={() => void start("build", startBuild)} />
            )}
            {startError !== undefined && startError !== error && (
                <ErrorText>{startError}</ErrorText>
            )}
            {fromDrafts && drafts.error !== undefined && <ErrorText>{drafts.error}</ErrorText>}
            {choices !== null && (
                <SetAsideNotice setAside={choices.setAsideLocks}
                    locks={adjustments.data?.locks ?? []} />
            )}
            {hasAdjustments && (
                <Button title="Οι αλλαγές μου" secondary
                    onPress={() => router.push("/adjustments")} />
            )}
            {adjustments.error !== undefined && error === undefined && (
                <ErrorText>{adjustments.error}</ErrorText>
            )}
            {choices !== null && shownId !== undefined && (
                <Section title="Ποιο θέλεις;">
                    <Choices label="Δες" options={options(choices, newestId(status))}
                        value={shownId} onChange={pick} />
                    {canAskAnother && (
                        <Button title="Κι άλλη εναλλακτική" secondary busy={busy("another")}
                            disabled={adjusting.sendingId !== undefined}
                            onPress={() => void start("another", startAnother)} />
                    )}
                    <Choice choices={choices} shownId={shownId} activeId={active.data?.id}
                        day={{ day, pick: pickDay,
                            disabled: adjusting.sendingId !== undefined }}
                        choosing={choosing} adjust={underway ? undefined : {
                            adjusting, adjustments: adjustments.data,
                            disabled: busy("build") || busy("another"),
                        }} />
                </Section>
            )}
        </Screen>
    );
}
