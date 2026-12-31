import { router } from "expo-router";
import { useCallback, useState } from "react";
import { Alert } from "react-native";

import { useLoadOnFocus } from "../api/hooks";
import { Day, TeachingWeek, TimetableLesson } from "../api/types";
import { CancelFailure, Proposal, useCancel } from "../api/useCancel";
import { today } from "../clock";
import { weekHtml } from "../files/timetableHtml";
import { missingItems } from "../missing";
import { datedSlotText, DAY_NAMES, weekDates, weekText } from "../texts";
import { dateOf, datePlus } from "../time";
import { Button, ErrorText, Loading, Paragraph, Screen, Title } from "../ui/components";
import { firstDay, ShownDay } from "../ui/DayPicker";
import { ExportButton } from "../ui/ExportButton";
import { ListRow } from "../ui/inputs";
import { DayLessons } from "../ui/TimetableView";
import { ChangeList, NotHeldList, whoText } from "../ui/WeekChanges";

/** Emails leave only when the teacher asks for it. */
const TELL_THEM = "Οι μαθητές δεν ειδοποιούνται μόνοι τους. Μετά, πάτησε «Στείλε τις αλλαγές "
    + "στους μαθητές».";

/** Asks whether the lesson is to be made up; a third button leaves everything as it is. */
function askHow(lesson: TimetableLesson, weekStart: string,
    onAnswer: (makeUp: boolean) => void) {
    const group = lesson.students.length > 1
        ? " Ακυρώνεται για όλη την ομάδα. Αν λείπει μόνο ένας μαθητής και οι άλλοι κάνουν "
            + "μάθημα, δεν χρειάζεται ακύρωση."
        : "";
    Alert.alert("Να αναπληρωθεί;",
        `${whoText(lesson)}, ${datedSlotText(weekStart, lesson)}.${group}`, [
            { text: "Όχι, άσ' το", style: "cancel" },
            { text: "Χωρίς αναπλήρωση", onPress: () => onAnswer(false) },
            { text: "Με αναπλήρωση", onPress: () => onAnswer(true) },
        ], { cancelable: true });
}

function Failure({ failure, onFix }: {
    failure: CancelFailure | undefined;
    /** The teacher goes to fill in what is missing: the message will not hold after that. */
    onFix: () => void;
}) {
    if (failure === undefined) {
        return null;
    }
    // A preference that no longer fits stops a new timetable, not a cancellation.
    const missing = failure.missing === undefined ? []
        : missingItems({ ...failure.missing, preferences: [] });
    return (
        <>
            <ErrorText>{failure.text}</ErrorText>
            {missing.map((item) => (
                <ListRow key={item.text} text={item.text} action="Διόρθωσε"
                    onAction={() => {
                        onFix();
                        router.push(item.href);
                    }} />
            ))}
        </>
    );
}

/** What would change, for the teacher to accept or leave. */
function ProposalScreen({ proposal, cancelling }: {
    proposal: Proposal;
    cancelling: ReturnType<typeof useCancel>;
}) {
    const { week, cancelled, makeUp } = proposal;
    const { weekStart, makeUps, moves, noMakeUp } = week;
    return (
        <Screen>
            <Title>Να γίνει έτσι;</Title>
            <Paragraph>Τίποτα δεν έχει αλλάξει ακόμα.</Paragraph>
            {!makeUp && (
                <NotHeldList title="Δεν θα γίνει" weekStart={weekStart} lessons={[cancelled]} />
            )}
            <NotHeldList title="Δεν βρέθηκε ώρα για αναπλήρωση" weekStart={weekStart}
                lessons={noMakeUp}
                hint="Αν συνεχίσεις, το μάθημα θα χαθεί για αυτή τη φορά." />
            <ChangeList title="Αναπλήρωση" weekStart={weekStart} changes={makeUps} />
            <ChangeList title="Αλλάζουν ώρα και αυτά" weekStart={weekStart} changes={moves} />
            {moves.length === 0 && <Paragraph>Κανένα άλλο μάθημα δεν αλλάζει ώρα.</Paragraph>}
            <Paragraph>{TELL_THEM}</Paragraph>
            <Button title="Ναι, να γίνει" busy={cancelling.busy}
                onPress={() => void cancelling.confirm(proposal)} />
            <Button title="Όχι, άσ' το όπως ήταν" secondary disabled={cancelling.busy}
                onPress={cancelling.drop} />
        </Screen>
    );
}

/** The changes already confirmed for the week, and the way to take them all back. */
function Confirmed({ week, cancelling }: {
    week: TeachingWeek;
    cancelling: ReturnType<typeof useCancel>;
}) {
    const { weekStart, makeUps, moves, notHeld, canUndo } = week;
    if (makeUps.length + moves.length + notHeld.length === 0) {
        return null;
    }
    function askToUndo() {
        Alert.alert(`Να γυρίσει όπως ήταν η ${weekDates(weekStart)};`,
            "Βγαίνουν όλες οι αλλαγές της μαζί. Αν τις έχεις στείλει ή "
                + "πει στους μαθητές, πρέπει να τους ενημερώσεις ξανά.", [
                { text: "Όχι", style: "cancel" },
                { text: "Ναι, όπως ήταν", style: "destructive",
                    onPress: () => void cancelling.undo(weekStart) },
            ]);
    }
    return (
        <>
            <NotHeldList title="Δεν γίνονται" weekStart={weekStart} lessons={notHeld} />
            <ChangeList title="Αναπληρώσεις" weekStart={weekStart} changes={makeUps} />
            <ChangeList title="Άλλαξαν ώρα" weekStart={weekStart} changes={moves} />
            {canUndo
                ? <Button title="Γύρνα την εβδομάδα όπως ήταν" secondary
                    disabled={cancelling.busy} onPress={askToUndo} />
                : <Paragraph>
                    Οι αλλαγές δεν γυρίζουν πια πίσω: ήρθε η ώρα κάποιου από αυτά τα μαθήματα.
                </Paragraph>}
        </>
    );
}

/** Why no lesson of the day has a button, if none has; nothing while one can be cancelled. */
function limitText(week: TeachingWeek, day: Day): string | undefined {
    const hasBegun = (lesson: TimetableLesson) => week.begunLessonIds.includes(lesson.id);
    const ofDay = week.lessons.filter((lesson) => lesson.day === day);
    if (week.lessons.length === 0) {
        return "Η εβδομάδα δεν έχει μαθήματα.";
    }
    if (week.lessons.every(hasBegun)) {
        return "Όλα τα μαθήματα της εβδομάδας έχουν ήδη ξεκινήσει ή γίνει.";
    }
    if (week.cancellationsLeft <= 0) {
        return "Η εβδομάδα έχει ήδη δύο ακυρώσεις. Παραπάνω δεν γίνονται.";
    }
    return ofDay.length > 0 && ofDay.every(hasBegun)
        ? "Τα μαθήματα αυτής της μέρας έχουν ήδη ξεκινήσει ή γίνει. Για ακύρωση, πάτησε άλλη μέρα."
        : undefined;
}

/** The lessons of one day of a week as they take place, each with a button to cancel it. */
function WeekLessons({ week, shown, cancelling }: {
    week: TeachingWeek;
    shown: ShownDay;
    cancelling: ReturnType<typeof useCancel>;
}) {
    const marks = new Map([
        ...week.moves.map(({ lesson }) => [lesson.id, "Άλλαξε ώρα"] as const),
        ...week.makeUps.map(({ lesson }) => [lesson.id, "Αναπλήρωση"] as const),
    ]);
    const canCancel = (lesson: TimetableLesson) => week.cancellationsLeft > 0
        && !week.begunLessonIds.includes(lesson.id);
    return (
        <DayLessons lessons={week.lessons} shown={shown} marks={marks}
            dayTitle={`${DAY_NAMES[shown.day]} ${dateOf(week.weekStart, shown.day)}`}>
            {(lesson) => (
                <>
                    {canCancel(lesson) && (
                        <Button title="Ακύρωση" secondary disabled={cancelling.busy}
                            busy={cancelling.proposingId === lesson.id}
                            label={`Ακύρωση: ${datedSlotText(week.weekStart, lesson)} · `
                                + whoText(lesson)}
                            onPress={() => askHow(lesson, week.weekStart, (makeUp) => {
                                // Stay on this day, whatever becomes of its lessons.
                                shown.pick(lesson.day);
                                void cancelling.propose(week.weekStart, lesson, makeUp);
                            })} />
                    )}
                    {cancelling.failure?.lessonId === lesson.id && (
                        <Failure failure={cancelling.failure} onFix={cancelling.forget} />
                    )}
                </>
            )}
        </DayLessons>
    );
}

/**
 * One week of the timetable in use, this one first: cancel a lesson, see what the server
 * proposes, and confirm it for that week only. The timetable itself never changes here.
 */
export default function CancellationsScreen() {
    const [shownStart, setShownStart] = useState<string>();
    // Here, not beside the lessons: it must outlive the proposal, which takes the whole screen.
    const [pickedDay, setPickedDay] = useState<Day>();
    const current = useLoadOnFocus<TeachingWeek>("/api/weeks/current", {
        absentIfNotFound: true,
    });
    const other = useLoadOnFocus<TeachingWeek>(
        shownStart === undefined ? null : `/api/weeks/${shownStart}`);
    const { reload: reloadCurrent } = current;
    const { reload: reloadOther } = other;
    const cancelling = useCancel(useCallback(async () => {
        const read = await Promise.all([reloadCurrent(), reloadOther()]);
        return read.every(Boolean);
    }, [reloadCurrent, reloadOther]));

    if (cancelling.unread !== undefined) {
        return <Loading error={cancelling.unread} onRetry={() => void cancelling.readAgain()} />;
    }
    if (current.absent) {
        return (
            <Screen>
                <Paragraph>Δεν έχεις διαλέξει πρόγραμμα ακόμα.</Paragraph>
                <Button title="Επιλογές προγράμματος" onPress={() => router.push("/build")} />
            </Screen>
        );
    }
    const shown = shownStart === undefined ? current : other;
    const week = shown.data;
    // Never a week under the name of another, such as the last one when the next is not read.
    if (current.data === undefined || week === undefined
        || (shownStart !== undefined && week.weekStart !== shownStart)) {
        return <Loading error={current.data === undefined ? current.error : shown.error}
            onRetry={() => void Promise.all([reloadCurrent(), reloadOther()])} />;
    }
    if (cancelling.proposal !== undefined) {
        // A key of its own: it opens at its top, not where the teacher had scrolled.
        return <ProposalScreen key="proposal" proposal={cancelling.proposal}
            cancelling={cancelling} />;
    }
    const thisWeek = current.data.weekStart;
    const day = pickedDay ?? firstDay(week.lessons, shownStart === undefined ? today() : "MONDAY");
    const limit = limitText(week, day);
    const besideItsLesson = week.lessons
        .some((lesson) => lesson.id === cancelling.failure?.lessonId && lesson.day === day);

    function pickDay(picked: Day) {
        setPickedDay(picked);
        // What is beside a lesson goes with it; what is about the whole week stays.
        if (cancelling.failure?.lessonId !== undefined) {
            cancelling.forget();
        }
    }

    function show(weekStart: string) {
        cancelling.forget();
        setPickedDay(undefined);
        setShownStart(weekStart === thisWeek ? undefined : weekStart);
    }

    return (
        <Screen key={week.weekStart}>
            <Title>{weekText(week.weekStart, thisWeek)}</Title>
            <Button title="Επόμενη εβδομάδα" secondary disabled={cancelling.busy}
                onPress={() => show(datePlus(week.weekStart, 7))} />
            {week.weekStart > thisWeek && (
                <Button title="Προηγούμενη εβδομάδα" secondary disabled={cancelling.busy}
                    onPress={() => show(datePlus(week.weekStart, -7))} />
            )}
            {shown.error !== undefined && <ErrorText>{shown.error}</ErrorText>}
            {!besideItsLesson && (
                <Failure failure={cancelling.failure} onFix={cancelling.forget} />
            )}
            <Confirmed week={week} cancelling={cancelling} />
            {/* Without changes too: those taken back may have been told. */}
            <Button title="Στείλε τις αλλαγές στους μαθητές" secondary disabled={cancelling.busy}
                onPress={() => router.push("/week-emails")} />
            {week.lessons.length + week.notHeld.length > 0 && (
                <ExportButton name={`programma-${week.weekStart}`} html={() => weekHtml(week)}
                    excelPath={`/api/weeks/${week.weekStart}/excel`} disabled={cancelling.busy} />
            )}
            {limit !== undefined && <Paragraph>{limit}</Paragraph>}
            {week.lessons.length > 0 && (
                <WeekLessons week={week} cancelling={cancelling}
                    shown={{ day, pick: pickDay, disabled: cancelling.busy }} />
            )}
        </Screen>
    );
}
